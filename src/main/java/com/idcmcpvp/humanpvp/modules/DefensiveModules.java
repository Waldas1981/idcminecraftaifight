package com.idcmcpvp.humanpvp.modules;

import net.minecraft.client.KeyMapping;
import net.minecraft.world.item.ItemStack;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.combat.Defense;
import com.idcmcpvp.humanpvp.combat.Placer;
import com.idcmcpvp.humanpvp.event.CombatEvents;
import com.idcmcpvp.humanpvp.module.Category;
import com.idcmcpvp.humanpvp.module.Module;
import com.idcmcpvp.humanpvp.module.ModuleManager;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class DefensiveModules {
	private DefensiveModules() {}

	public static void register(ModuleManager mm) {
		mm.add(new WTapModule("w_tapping", "W-Tapping",
				"Sprint-hit, release forward for a moment, sprint-hit again to cycle upward knockback."));
		mm.add(new TotemTapModule());
		mm.add(new JumpTimingModule());
		mm.add(new PearlFlashModule());
		mm.add(new AutoShieldModule());
		mm.add(new FiretickModule());
		mm.add(new FirefightingModule());
		mm.add(new TopblockModule());
		mm.add(new BlockingOffModule());
	}

	// ------------------------------------------------------------- W-tap

	private static long wTapNext;        // when the next w-tap step may run
	private static int wTapPhase;        // 0 idle, 1 release forward, 2 re-press
	private static boolean releasedByUs;
	private static long wTapAttackSeen;

	/** Shared sprint-reset logic used by W-Tapping and Totem Tapping. */
	private static void wTapTick(Minecraft mc, boolean requireTotem) {
		if (requireTotem
				&& !mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
				&& !mc.player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) {
			return;
		}
		long now = System.nanoTime();

		// schedule a tap right after each of our swings
		if (CombatEvents.lastAttackNanos != wTapAttackSeen && CombatEvents.recentlyAttacked(250_000_000L)) {
			wTapAttackSeen = CombatEvents.lastAttackNanos;
			if (wTapPhase == 0) {
				wTapPhase = 1;
				wTapNext = now + Human.rand(25, 65) * 1_000_000L;
			}
		}

		if (wTapPhase == 0) return;
		if (!Human.past(wTapNext)) return;

		if (wTapPhase == 1) {
			// let go of W for a moment, drop sprint
			if (mc.options.keyUp.isDown()) {
				KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
				releasedByUs = true;
			} else {
				releasedByUs = false;
			}
			mc.player.setSprinting(false);
			wTapPhase = 2;
			wTapNext = now + Human.rand(55, 120) * 1_000_000L;
		} else if (wTapPhase == 2) {
			if (releasedByUs) {
				KeyMapping.set(mc.options.keyUp.getDefaultKey(), true);
				releasedByUs = false;
			}
			mc.player.setSprinting(true);
			wTapPhase = 0;
		}
	}

	private static void wTapReset() {
		wTapPhase = 0;
		if (releasedByUs) {
			// best effort: don't leave the key stuck; the next tick fixes state
			releasedByUs = false;
		}
	}

	public static class WTapModule extends Module {
		public WTapModule(String id, String name, String desc) {
			super(id, name, desc, Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			wTapTick(mc, false);
		}

		@Override
		public void onDisable(Minecraft mc) {
			wTapReset();
		}
	}

	public static class TotemTapModule extends Module {
		public TotemTapModule() {
			super("totem_tapping", "Totem Tapping",
					"W-Tap while holding a totem so you trade knockback safely.",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			wTapTick(mc, true);
		}

		@Override
		public void onDisable(Minecraft mc) {
			wTapReset();
		}
	}

	// -------------------------------------------------------- jump timing

	private static long jumpAt;
	private static long jumpCooldown;
	private static int lastHurtTime;

	public static class JumpTimingModule extends Module {
		public JumpTimingModule() {
			super("jump_timing", "Jump Timing",
					"Jumps just as an opponent hitcrystals you so their upward knockback sends you back and down instead.",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			if (mc.gui.screen() != null) return;
			long now = System.nanoTime();
			int hurt = mc.player.hurtTime;
			boolean freshHit = hurt > lastHurtTime || (lastHurtTime == 0 && hurt >= 8);
			lastHurtTime = hurt;

			if (freshHit && jumpAt == 0 && Human.ready(jumpCooldown)) {
				jumpAt = now + Human.rand(30, 95) * 1_000_000L;
			}
			if (hurt == 0) {
				// hit ended; don't fire stale jumps
				if (jumpAt != 0 && now > jumpAt + 200_000_000L) jumpAt = 0;
			}
			if (jumpAt != 0 && Human.past(jumpAt)) {
				jumpAt = 0;
				jumpCooldown = now + Human.rand(500, 1100) * 1_000_000L;
				mc.player.jumpFromGround();
			}
		}

		@Override
		public void onDisable(Minecraft mc) {
			jumpAt = 0;
			lastHurtTime = 0;
		}
	}

	// -------------------------------------------------------- pearl flash

	private enum PF { IDLE, SWITCH, AIM, USE, BACK }

	private static PF pfState = PF.IDLE;
	private static long pfDeadline;
	private static int pfSlot = -1;
	private static int pfOrigSlot = -1;
	private static long pfCooldown;
	private static final Placer pfPlacer = new Placer();

	public static class PearlFlashModule extends Module {
		public PearlFlashModule() {
			super("pearl_flashing", "Pearl Flashing",
					"Pearls into the ground right after taking a hit for 0.5s of i-frames and no knockback.",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			long now = System.nanoTime();
			switch (pfState) {
				case IDLE -> {
					if (!Human.ready(pfCooldown)) return;
					if (HumanPvPClient.crystal.busy() || HumanPvPClient.inv.busy()) return;
					boolean hit = CombatEvents.recentlyDamaged(450_000_000L) || mc.player.hurtTime >= 6;
					if (!hit || mc.gui.screen() != null) return;
					if (mc.player.getCooldowns().isOnCooldown(new ItemStack(Items.ENDER_PEARL))) return;
					int slot = Placer.findHotbar(mc, Items.ENDER_PEARL);
					if (slot < 0) return;
					pfSlot = slot;
					pfOrigSlot = mc.player.getInventory().getSelectedSlot() + 36;
					pfState = PF.SWITCH;
					pfDeadline = now + Human.rand(40, 120) * 1_000_000L;
				}
				case SWITCH -> {
					if (mc.gui.screen() != null) { pfAbort(mc); return; }
					if (!Human.past(pfDeadline)) return;
					if (pfPlacer.ensureSelected(mc, pfSlot)) {
						// look at the ground right in front of our feet
						float yaw = (float) Math.toRadians(mc.player.getYRot());
						Vec3 point = new Vec3(
								mc.player.getX() - Math.sin(yaw) * 0.4,
								mc.player.getY() - 1.4,
								mc.player.getZ() + Math.cos(yaw) * 0.4);
						HumanPvPClient.utilAim.lookAt(mc, point);
						pfState = PF.AIM;
					}
				}
				case AIM -> {
					if (mc.gui.screen() != null) { pfAbort(mc); return; }
					if (HumanPvPClient.utilAim.isActive()) return;
					Placer.useItem(mc, InteractionHand.MAIN_HAND);
					pfState = PF.BACK;
					pfDeadline = now + Human.rand(180, 380) * 1_000_000L;
				}
				case BACK -> {
					if (!Human.past(pfDeadline)) return;
					pfCooldown = now + Human.rand(3500, 6000) * 1_000_000L;
					if (pfPlacer.ensureSelected(mc, pfOrigSlot)) {
						pfState = PF.IDLE;
					}
				}
			}
		}

		private void pfAbort(Minecraft mc) {
			if (pfOrigSlot >= 0) pfPlacer.ensureSelected(mc, pfOrigSlot);
			pfState = PF.IDLE;
			pfCooldown = System.nanoTime() + 2_000_000_000L;
		}

		@Override
		public void onDisable(Minecraft mc) {
			if (pfState != PF.IDLE && pfOrigSlot >= 0) pfPlacer.ensureSelected(mc, pfOrigSlot);
			pfState = PF.IDLE;
		}
	}

	// --------------------------------------------------------- auto shield

	private static boolean shielding;
	private static long shieldReleaseAt;

	public static class AutoShieldModule extends Module {
		public AutoShieldModule() {
			super("auto_shield", "Auto Shield",
					"Raises a shield the moment a crystal appears next to you (shield must be in offhand or main hand).",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			if (mc.gui.screen() != null) return;
			long now = System.nanoTime();

			boolean threat = false;
			AABB box = new AABB(
					mc.player.getX() - 3.5, mc.player.getY() - 3.0, mc.player.getZ() - 3.5,
					mc.player.getX() + 3.5, mc.player.getY() + 4.0, mc.player.getZ() + 3.5);
			threat = !mc.level.getEntitiesOfClass(EndCrystal.class, box, e -> true).isEmpty();

			boolean offhandShield = mc.player.getOffhandItem().is(Items.SHIELD);
			boolean mainShield = mc.player.getMainHandItem().is(Items.SHIELD);

			if (threat && (offhandShield || mainShield) && !shielding) {
				InteractionHand hand = offhandShield ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
				if (!mc.player.isUsingItem()) {
					Placer.useItem(mc, hand);
					shielding = true;
					shieldReleaseAt = 0;
				}
			}

			if (shielding) {
				boolean stillThreat = !mc.level.getEntitiesOfClass(EndCrystal.class, box, e -> true).isEmpty();
				if (stillThreat) {
					shieldReleaseAt = 0;
				} else if (shieldReleaseAt == 0) {
					shieldReleaseAt = now + Human.rand(250, 600) * 1_000_000L;
				} else if (Human.past(shieldReleaseAt)) {
					if (mc.player.isUsingItem()) mc.player.stopUsingItem();
					shielding = false;
					shieldReleaseAt = 0;
				}
			}
		}

		@Override
		public void onDisable(Minecraft mc) {
			shielding = false;
			shieldReleaseAt = 0;
			if (mc.player != null && mc.player.isUsingItem()) mc.player.stopUsingItem();
		}
	}

	// ------------------------------------------------------------ firetick

	private static long fireDeadline;
	private static long fireWalkUntil;
	private static int firePhase; // 0 idle, 1 aiming, 2 walking
	private static long fireNextScan;

	public static class FiretickModule extends Module {
		public FiretickModule() {
			super("firetick", "Firetick",
					"Steps into fire during a fight so its damage keeps refreshing your i-frames and cuts incoming knockback.",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			long now = System.nanoTime();
			if (mc.player.isOnFire()) {
				// stay in it - that's the point
				if (firePhase != 0) {
					KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
					firePhase = 0;
				}
				return;
			}
			if (mc.gui.screen() != null) {
				if (firePhase != 0) {
					KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
					firePhase = 0;
				}
				return;
			}

			if (firePhase == 2) {
				if (now > fireWalkUntil) {
					KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
					firePhase = 0;
					fireDeadline = now + Human.rand(600, 1300) * 1_000_000L;
				}
				return;
			}
			if (firePhase == 1) {
				if (HumanPvPClient.utilAim.isActive()) return;
				// camera settled - now walk in
				KeyMapping.set(mc.options.keyUp.getDefaultKey(), true);
				mc.player.setSprinting(false);
				firePhase = 2;
				fireWalkUntil = now + Human.rand(1600, 3000) * 1_000_000L;
				return;
			}

			if (!Human.ready(fireDeadline)) return;
			if (!Human.ready(fireNextScan)) return;
			fireNextScan = now + Human.rand(200, 500) * 1_000_000L;

			// nearest fire within 7 blocks
			BlockPos fire = null;
			BlockPos origin = mc.player.blockPosition();
			double bd = 49;
			for (int x = -7; x <= 7; x++) {
				for (int y = -3; y <= 3; y++) {
					for (int z = -7; z <= 7; z++) {
						BlockPos p = origin.offset(x, y, z);
						if (!(mc.level.getBlockState(p).getBlock() instanceof BaseFireBlock)) continue;
						double d = x * x + y * y + z * z;
						if (d < bd) {
							bd = d;
							fire = p;
						}
					}
				}
			}
			if (fire == null) {
				fireDeadline = now + Human.rand(800, 1600) * 1_000_000L;
				return;
			}
			if (HumanPvPClient.utilAim.isActive()) return;
			Vec3 fp = new Vec3(fire.getX() + 0.5, fire.getY() + 0.2, fire.getZ() + 0.5);
			HumanPvPClient.utilAim.lookAt(mc, fp);
			firePhase = 1;
		}

		@Override
		public void onDisable(Minecraft mc) {
			firePhase = 0;
			if (mc.options != null) KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
		}
	}

	// --------------------------------------------------------- firefighting

	private static long ffNext;
	private static boolean ffPending;
	private static BlockPos ffFire;
	private static final Placer ffPlacer = new Placer();

	public static class FirefightingModule extends Module {
		public FirefightingModule() {
			super("firefighting", "Firefighting",
					"Extinguishes fire near your opponent so they cannot use fire i-frames against you.",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			if (mc.gui.screen() != null) return;
			if (HumanPvPClient.crystal.busy() || HumanPvPClient.inv.busy()) return;
			long now = System.nanoTime();

			if (ffPending) {
				if (HumanPvPClient.utilAim.isActive()) return;
				BlockPos below = ffFire.down();
				Placer.placeBlock(mc, below, net.minecraft.core.Direction.UP,
						new Vec3(below.getX() + 0.5, below.getY() + 1.0, below.getZ() + 0.5));
				ffPending = false;
				ffFire = null;
				ffNext = now + Human.rand(
						HumanPvPClient.config.placeMin,
						HumanPvPClient.config.placeMax) * 1_000_000L
						+ Human.rand(200, 600) * 1_000_000L;
				return;
			}
			if (!Human.ready(ffNext)) return;
			if (HumanPvPClient.utilAim.isActive()) return;

			Player target = com.idcmcpvp.humanpvp.util.TargetUtils.find(mc, 8);
			if (target == null) return;

			BlockPos fire = null;
			BlockPos origin = target.blockPosition();
			for (int x = -4; x <= 4 && fire == null; x++) {
				for (int y = -2; y <= 3 && fire == null; y++) {
					for (int z = -4; z <= 4 && fire == null; z++) {
						BlockPos p = origin.offset(x, y, z);
						if (mc.level.getBlockState(p).getBlock() instanceof BaseFireBlock) fire = p;
					}
				}
			}
			if (fire == null) {
				ffNext = now + Human.rand(500, 1100) * 1_000_000L;
				return;
			}
			int slot = Placer.findHotbar(mc, Items.OBSIDIAN);
			if (slot < 0) {
				ffNext = now + Human.rand(700, 1500) * 1_000_000L;
				return;
			}
			if (!ffPlacer.ensureSelected(mc, slot)) return;
			BlockPos below = fire.down();
			if (!Placer.isSolidSupport(mc.level.getBlockState(below))) {
				ffNext = now + Human.rand(500, 1000) * 1_000_000L;
				return;
			}
			ffPending = true;
			ffFire = fire;
			HumanPvPClient.utilAim.lookAt(mc,
					new Vec3(below.getX() + 0.5, below.getY() + 1.0, below.getZ() + 0.5));
		}

		@Override
		public void onDisable(Minecraft mc) {
			ffPending = false;
			ffFire = null;
		}
	}

	// -------------------------------------------------- topblock / blocking off

	public static class TopblockModule extends Module {
		public TopblockModule() {
			super("topblocking", "Topblocking",
					"Places blocks on your preplaced obsidian so opponents cannot crystal it.",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			Defense.tick(mc, Defense.Cover.TOP);
		}
	}

	public static class BlockingOffModule extends Module {
		public BlockingOffModule() {
			super("blocking_off", "Blocking Off",
					"Covers the sides of your own obsidian with other blocks so enemies cannot place crystals on it.",
				Category.DEFENSIVE);
		}

		@Override
		public void onTick(Minecraft mc) {
			Defense.tick(mc, Defense.Cover.SIDES);
		}
	}
}
