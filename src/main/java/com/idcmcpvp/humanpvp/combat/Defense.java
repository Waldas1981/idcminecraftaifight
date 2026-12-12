package com.idcmcpvp.humanpvp.combat;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.util.Human;
import com.idcmcpvp.humanpvp.util.TargetUtils;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Defensive building: cover your own obsidian so enemies cannot crystal it.
 * TOP      - plain block on top of the obsidian (topblocking)
 * SIDES    - cover the sides facing open air (blocking off)
 * CONTAINER - chest / anvil on top, forces them into a GUI (container guard)
 */
public final class Defense {

	public enum Cover { TOP, SIDES, CONTAINER }

	private static final Map<String, Long> covered = new HashMap<>();
	private static long nextActionAt = 0;
	private static final Placer placer = new Placer();

	// one pending action at a time (turn camera, then click)
	private static boolean pending;
	private static BlockPos pendingAgainst;
	private static Direction pendingFace;
	private static String pendingKey;

	private Defense() {}

	public static void tick(Minecraft mc, Cover mode) {
		if (mc.player == null || mc.level == null || mc.gameMode == null) return;
		if (mc.gui.screen() != null) return;
		if (HumanPvPClient.crystal.busy() || HumanPvPClient.inv.busy()) return;
		if (!Human.ready(nextActionAt)) return;
		long now = System.nanoTime();

		if (pending) {
			if (HumanPvPClient.utilAim.isActive()) return; // still turning
			boolean ok = Placer.placeBlock(mc, pendingAgainst, pendingFace,
					faceCenter(pendingAgainst, pendingFace));
			if (ok) covered.put(pendingKey, now);
			pending = false;
			nextActionAt = now + Human.deadline(
					HumanPvPClient.config.placeMin,
					HumanPvPClient.config.placeMax) - now + Human.rand(150, 500) * 1_000_000L;
			return;
		}

		Player target = TargetUtils.find(mc, HumanPvPClient.config.crystalRange + 2);
		BlockPos origin = mc.player.blockPosition();

		BlockPos foundObsidian = null;
		Direction foundFace = null;
		String foundKey = null;

		outer:
		for (int x = -3; x <= 3; x++) {
			for (int y = -2; y <= 2; y++) {
				for (int z = -3; z <= 3; z++) {
					BlockPos p = origin.offset(x, y, z);
					BlockState st = mc.level.getBlockState(p);
					if (st.getBlock() != Blocks.OBSIDIAN) continue;

					// never cover obsidian the crystal engine is fighting over
					if (target != null) {
						double dx = target.getX() - (p.getX() + 0.5);
						double dz = target.getZ() - (p.getZ() + 0.5);
						if (Math.sqrt(dx * dx + dz * dz) < 3.5) continue;
					}
					// don't touch obsidian with a crystal on it
					AABB around = new AABB(p.getX() - 1, p.getY() - 1, p.getZ() - 1,
							p.getX() + 2, p.getY() + 3, p.getZ() + 2);
					if (!mc.level.getEntitiesOfClass(EndCrystal.class, around, e -> true).isEmpty()) {
						continue;
					}

					if (mode == Cover.SIDES) {
						for (Direction d : Direction.Plane.HORIZONTAL) {
							BlockPos side = p.relative(d);
							if (!mc.level.getBlockState(side).isAir()) continue;
							if (side.equals(mc.player.blockPosition()) || side.equals(mc.player.blockPosition().up())) continue;
							String key = key(p, d.getName());
							if (covered.containsKey(key)) continue;
							foundObsidian = p;
							foundFace = d;
							foundKey = key;
							break outer;
						}
					} else {
						BlockPos up = p.up();
						if (!mc.level.getBlockState(up).isAir()) continue;
						if (up.equals(mc.player.blockPosition())) continue;
						String key = key(p, mode == Cover.CONTAINER ? "c" : "t");
						if (covered.containsKey(key)) continue;
						foundObsidian = p;
						foundFace = Direction.UP;
						foundKey = key;
						break outer;
					}
				}
			}
		}

		if (foundObsidian == null) {
			nextActionAt = now + Human.rand(400, 900) * 1_000_000L;
			return;
		}

		Item mat = mode == Cover.CONTAINER ? containerItem(mc) : Items.OBSIDIAN;
		if (mat == null) {
			nextActionAt = now + Human.rand(600, 1400) * 1_000_000L;
			return;
		}
		int slot = Placer.findHotbar(mc, mat);
		if (slot < 0) {
			nextActionAt = now + Human.rand(600, 1400) * 1_000_000L;
			return;
		}
		if (!placer.ensureSelected(mc, slot)) return;

		// aim first, click on a later tick once the camera settled
		if (HumanPvPClient.utilAim.isActive()) return;
		pending = true;
		pendingAgainst = foundObsidian;
		pendingFace = foundFace;
		pendingKey = foundKey;
		HumanPvPClient.utilAim.lookAt(mc, faceCenter(foundObsidian, foundFace));
	}

	public static void reset() {
		pending = false;
		nextActionAt = 0;
	}

	private static String key(BlockPos p, String suffix) {
		return p.getX() + "," + p.getY() + "," + p.getZ() + "|" + suffix;
	}

	private static Vec3 faceCenter(BlockPos p, Direction f) {
		return new Vec3(
				p.getX() + 0.5 + f.getStepX() * 0.5,
				p.getY() + 0.5 + f.getStepY() * 0.5,
				p.getZ() + 0.5 + f.getStepZ() * 0.5);
	}

	private static Item containerItem(Minecraft mc) {
		if (Placer.findHotbar(mc, Items.CHEST) >= 0) return Items.CHEST;
		if (Placer.findHotbar(mc, Items.ANVIL) >= 0) return Items.ANVIL;
		return null;
	}
}
