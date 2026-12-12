package com.idcmcpvp.humanpvp.event;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Central runtime state: attack attempts, damage taken, own totem pops and
 * the totem state of nearby players (used by chainpopping).
 */
public final class CombatEvents {
	private CombatEvents() {}

	// our own melee
	public static volatile long lastAttackNanos = 0;

	// damage tracking
	public static volatile long damageNanos = 0;
	private static float lastHealth = -1;

	// own totem tracking
	public static volatile long selfPopNanos = 0;
	public static volatile long selfTotemEquippedNanos = 0;
	private static boolean prevSelfTotem = false;

	// per-target offhand totem tracking
	private static final Map<UUID, Boolean> targetHasTotem = new HashMap<>();
	private static final Map<UUID, Long> targetPopTime = new HashMap<>();
	private static final Map<UUID, Long> targetReequipTime = new HashMap<>();

	public static void onAttackAttempt() {
		lastAttackNanos = System.nanoTime();
	}

	public static boolean recentlyAttacked(long withinNanos) {
		return lastAttackNanos != 0 && System.nanoTime() - lastAttackNanos < withinNanos;
	}

	public static boolean recentlyDamaged(long withinNanos) {
		return damageNanos != 0 && System.nanoTime() - damageNanos < withinNanos;
	}

	public static boolean selfPoppedRecently(long withinNanos) {
		return selfPopNanos != 0 && System.nanoTime() - selfPopNanos < withinNanos;
	}

	public static long timeSinceSelfPopMs() {
		return selfPopNanos == 0 ? Long.MAX_VALUE : (System.nanoTime() - selfPopNanos) / 1_000_000L;
	}

	/** Nanotime the target last popped a totem, or 0. */
	public static long popTime(UUID id) {
		Long t = targetPopTime.get(id);
		return t == null ? 0 : t;
	}

	/** True while we should keep crystaling the target (they hold / just used a totem). */
	public static boolean chainWindowActive(UUID id) {
		Long pop = targetPopTime.get(id);
		Long re = targetReequipTime.get(id);
		long now = System.nanoTime();
		if (pop != null && now - pop < 6_000_000_000L) return true;
		if (re != null && now - re < 6_000_000_000L) return true;
		Boolean has = targetHasTotem.get(id);
		return has != null && has;
	}

	public static void tick(MinecraftClient mc) {
		if (mc.player == null || mc.world == null) {
			lastAttackNanos = damageNanos = selfPopNanos = 0;
			lastHealth = -1;
			prevSelfTotem = false;
			targetHasTotem.clear();
			targetPopTime.clear();
			targetReequipTime.clear();
			return;
		}

		long now = System.nanoTime();

		// health drop = we got hit
		float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
		if (lastHealth >= 0 && hp < lastHealth - 0.01f) {
			damageNanos = now;
		}
		lastHealth = hp;

		// own totem pop / re-equip
		boolean hasTotem = mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
		if (prevSelfTotem && !hasTotem) {
			selfPopNanos = now;
		}
		if (!prevSelfTotem && hasTotem) {
			selfTotemEquippedNanos = now;
		}
		prevSelfTotem = hasTotem;

		// nearby players offhand totem state
		for (PlayerEntity p : mc.world.getPlayers()) {
			if (p == mc.player || p.isSpectator()) continue;
			double d = p.distanceTo(mc.player);
			if (d > 24) continue;
			UUID id = p.getUuid();
			boolean has = p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
			Boolean prev = targetHasTotem.get(id);
			if (prev != null) {
				if (prev && !has) targetPopTime.put(id, now);
				if (!prev && has) targetReequipTime.put(id, now);
			}
			targetHasTotem.put(id, has);
		}

		// cleanup far / gone players (roughly once a second)
		if (now % 1_000_000_000L < 50_000_000L) {
			Iterator<Map.Entry<UUID, Boolean>> it = targetHasTotem.entrySet().iterator();
			while (it.hasNext()) {
				UUID id = it.next().getKey();
				PlayerEntity p = mc.world.getPlayerByUuid(id);
				if (p == null || p.distanceTo(mc.player) > 40) {
					it.remove();
					targetPopTime.remove(id);
					targetReequipTime.remove(id);
				}
			}
		}
	}
}
