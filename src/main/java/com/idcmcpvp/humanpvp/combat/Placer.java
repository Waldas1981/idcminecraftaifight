package com.idcmcpvp.humanpvp.combat;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FireBlock;

/** Hotbar slot switching + block/entity interaction primitives. */
public final class Placer {
	/** Offhand slot id inside PlayerScreenHandler (vanilla layout, stable). */
	public static final int OFFHAND_SLOT = 45;

	private long switchReadyAt = 0;

	public void reset() {
		switchReadyAt = 0;
	}

	/** Index of the first hotbar slot (36..44) holding the item, or -1. */
	public static int findHotbar(MinecraftClient mc, Item item) {
		if (mc.player == null) return -1;
		net.minecraft.screen.PlayerScreenHandler h = mc.player.playerScreenHandler;
		for (int i = 36; i <= 44; i++) {
			Slot s = h.getSlot(i);
			if (s.getStack().isOf(item)) return i;
		}
		return -1;
	}

	/** Any slot 9..44 (main inventory or hotbar) holding the item, or -1. */
	public static int findInventory(MinecraftClient mc, Item item) {
		if (mc.player == null) return -1;
		net.minecraft.screen.PlayerScreenHandler h = mc.player.playerScreenHandler;
		for (int i = 9; i <= 44; i++) {
			Slot s = h.getSlot(i);
			if (s.getStack().isOf(item)) return i;
		}
		return -1;
	}

	public static int countInventory(MinecraftClient mc, Item item) {
		if (mc.player == null) return 0;
		net.minecraft.screen.PlayerScreenHandler h = mc.player.playerScreenHandler;
		int n = 0;
		for (int i = 9; i <= 44; i++) {
			ItemStack st = h.getSlot(i).getStack();
			if (st.isOf(item)) n += st.getCount();
		}
		return n;
	}

	/**
	 * Make sure the given handler slot index (36..44) is selected.
	 * Switches with a randomised human delay. Returns true when selected.
	 */
	public boolean ensureSelected(MinecraftClient mc, int slot) {
		if (mc.player == null || slot < 36 || slot > 44) return false;
		if (mc.player.getInventory().selectedSlot == slot - 36 && Human.ready(switchReadyAt)) {
			return true;
		}
		if (Human.past(switchReadyAt)) {
			mc.player.getInventory().selectedSlot = slot - 36;
			switchReadyAt = Human.deadline(
					HumanPvPClient.config.switchMin,
					HumanPvPClient.config.switchMax);
		}
		return false;
	}

	/** Perform a slot click in our own inventory (works with no screen open). */
	public static void click(MinecraftClient mc, int slotIndex, int button) {
		if (mc.player == null || mc.interactionManager == null) return;
		mc.interactionManager.clickSlot(
				mc.player.playerScreenHandler.syncId,
				slotIndex,
				button,
				SlotActionType.PICKUP,
				mc.player);
	}

	/** Place the currently held block against a face of {@code against}. */
	public static boolean placeBlock(MinecraftClient mc, BlockPos against, Direction face, Vec3d aimAt) {
		if (mc.player == null || mc.interactionManager == null) return false;
		Vec3d hit = aimAt != null ? aimAt : new Vec3d(
				against.getX() + 0.5 + face.getOffsetX() * 0.5,
				against.getY() + 0.5 + face.getOffsetY() * 0.5,
				against.getZ() + 0.5 + face.getOffsetZ() * 0.5);
		BlockHitResult result = new BlockHitResult(hit, face, against, false);
		ActionResult res = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, result);
		mc.player.swingHand(Hand.MAIN_HAND);
		return res.isAccepted();
	}

	public static void useItem(MinecraftClient mc, Hand hand) {
		if (mc.player == null || mc.interactionManager == null) return;
		mc.interactionManager.interactItem(mc.player, hand);
		mc.player.swingHand(hand);
	}

	public static void attack(MinecraftClient mc, net.minecraft.entity.Entity entity) {
		if (mc.player == null || mc.interactionManager == null) return;
		mc.interactionManager.attackEntity(mc.player, entity);
		mc.player.swingHand(Hand.MAIN_HAND);
	}

	/**
	 * Air cell directly under a target where an obsidian/anchor can be placed:
	 * first non-solid block above the first solid block under their feet that
	 * does not intersect the target's hitbox.
	 */
	public static BlockPos supportUnder(MinecraftClient mc, net.minecraft.entity.Entity target) {
		BlockPos feet = BlockPos.ofFloored(target.getX(), target.getY() - 0.02, target.getZ());
		for (int i = 0; i < 5; i++) {
			BlockPos solid = feet.down(i);
			BlockState st = mc.world.getBlockState(solid);
			if (!st.isAir() && st.getFluidState().isEmpty()) {
				BlockPos place = solid.up();
				BlockState ps = mc.world.getBlockState(place);
				if (!ps.isAir() || ps.getBlock() instanceof FireBlock) {
					// try to replace fire, otherwise blocked
					if (!(ps.getBlock() instanceof FireBlock)) return null;
				}
				if (new net.minecraft.util.math.Box(place)
						.intersects(com.idcmcpvp.humanpvp.util.TargetUtils.hitbox(target))) {
					return null; // target still clipping the spot, wait
				}
				return place;
			}
		}
		return null;
	}

	/** Horizontal neighbour of {@code base} that has solid support and air on top. */
	public static BlockPos adjacentSupported(MinecraftClient mc, BlockPos base) {
		Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
		for (Direction d : dirs) {
			BlockPos p = base.offset(d);
			BlockState above = mc.world.getBlockState(p);
			BlockState below = mc.world.getBlockState(p.down());
			if (above.isAir() && !below.isAir() && below.getFluidState().isEmpty()) {
				return p;
			}
		}
		return null;
	}

	/** Face of {@code under} to click so a block lands on top of it. */
	public static Direction upFace() {
		return Direction.UP;
	}

	/** True when we can safely detonate near ourselves (totem ready). */
	public static boolean safeToDetonate(MinecraftClient mc, Vec3d blast) {
		if (mc.player == null) return true;
		double d = mc.player.getEyePos().distanceTo(blast);
		if (d > 3.6) return true;
		return mc.player.getOffHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)
				|| mc.player.getMainHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING);
	}

	public static boolean isSolidSupport(BlockState st) {
		return !st.isAir() && st.getFluidState().isEmpty()
				&& st.getBlock() != Blocks.FIRE;
	}
}
