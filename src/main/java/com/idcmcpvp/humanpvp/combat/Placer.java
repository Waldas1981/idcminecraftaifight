package com.idcmcpvp.humanpvp.combat;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BaseFireBlock;

/** Hotbar slot switching + block/entity interaction primitives. */
public final class Placer {
	/** Offhand slot id inside PlayerScreenHandler (vanilla layout, stable). */
	public static final int OFFHAND_SLOT = 45;

	private long switchReadyAt = 0;

	public void reset() {
		switchReadyAt = 0;
	}

	/** Index of the first hotbar slot (36..44) holding the item, or -1. */
	public static int findHotbar(Minecraft mc, Item item) {
		if (mc.player == null) return -1;
		net.minecraft.world.inventory.InventoryMenu h = mc.player.inventoryMenu;
		for (int i = 36; i <= 44; i++) {
			Slot s = h.getSlot(i);
			if (s.getItem().is(item)) return i;
		}
		return -1;
	}

	/** Any slot 9..44 (main inventory or hotbar) holding the item, or -1. */
	public static int findInventory(Minecraft mc, Item item) {
		if (mc.player == null) return -1;
		net.minecraft.world.inventory.InventoryMenu h = mc.player.inventoryMenu;
		for (int i = 9; i <= 44; i++) {
			Slot s = h.getSlot(i);
			if (s.getItem().is(item)) return i;
		}
		return -1;
	}

	public static int countInventory(Minecraft mc, Item item) {
		if (mc.player == null) return 0;
		net.minecraft.world.inventory.InventoryMenu h = mc.player.inventoryMenu;
		int n = 0;
		for (int i = 9; i <= 44; i++) {
			ItemStack st = h.getSlot(i).getItem();
			if (st.is(item)) n += st.getCount();
		}
		return n;
	}

	/**
	 * Make sure the given handler slot index (36..44) is selected.
	 * Switches with a randomised human delay. Returns true when selected.
	 */
	public boolean ensureSelected(Minecraft mc, int slot) {
		if (mc.player == null || slot < 36 || slot > 44) return false;
		if (mc.player.getInventory().getSelectedSlot() == slot - 36 && Human.ready(switchReadyAt)) {
			return true;
		}
		if (Human.past(switchReadyAt)) {
			mc.player.getInventory().setSelectedSlot(slot - 36);
			switchReadyAt = Human.deadline(
					HumanPvPClient.config.switchMin,
					HumanPvPClient.config.switchMax);
		}
		return false;
	}

	/** Perform a slot click in our own inventory (works with no screen open). */
	public static void click(Minecraft mc, int slotIndex, int button) {
		if (mc.player == null || mc.gameMode == null) return;
		mc.gameMode.handleContainerInput(
				mc.player.inventoryMenu.containerId,
				slotIndex,
				button,
				ContainerInput.PICKUP,
				mc.player);
	}

	/** Place the currently held block against a face of {@code against}. */
	public static boolean placeBlock(Minecraft mc, BlockPos against, Direction face, Vec3 aimAt) {
		if (mc.player == null || mc.gameMode == null) return false;
		Vec3 hit = aimAt != null ? aimAt : new Vec3(
				against.getX() + 0.5 + face.getStepX() * 0.5,
				against.getY() + 0.5 + face.getStepY() * 0.5,
				against.getZ() + 0.5 + face.getStepZ() * 0.5);
		BlockHitResult result = new BlockHitResult(hit, face, against, false);
		InteractionResult res = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, result);
		mc.player.swing(InteractionHand.MAIN_HAND);
		return res.consumesAction();
	}

	public static void useItem(Minecraft mc, InteractionHand hand) {
		if (mc.player == null || mc.gameMode == null) return;
		mc.gameMode.useItem(mc.player, hand);
		mc.player.swing(hand);
	}

	public static void attack(Minecraft mc, net.minecraft.world.entity.Entity entity) {
		if (mc.player == null || mc.gameMode == null) return;
		mc.gameMode.attack(mc.player, entity);
		mc.player.swing(InteractionHand.MAIN_HAND);
	}

	/**
	 * Air cell directly under a target where an obsidian/anchor can be placed:
	 * first non-solid block above the first solid block under their feet that
	 * does not intersect the target's hitbox.
	 */
	public static BlockPos supportUnder(Minecraft mc, net.minecraft.world.entity.Entity target) {
		BlockPos feet = BlockPos.containing(target.getX(), target.getY() - 0.02, target.getZ());
		for (int i = 0; i < 5; i++) {
			BlockPos solid = feet.down(i);
			BlockState st = mc.level.getBlockState(solid);
			if (!st.isAir() && st.getFluidState().isEmpty()) {
				BlockPos place = solid.up();
				BlockState ps = mc.level.getBlockState(place);
				if (!ps.isAir() || ps.getBlock() instanceof BaseFireBlock) {
					// try to replace fire, otherwise blocked
					if (!(ps.getBlock() instanceof BaseFireBlock)) return null;
				}
				if (new net.minecraft.world.phys.AABB(place)
						.intersects(com.idcmcpvp.humanpvp.util.TargetUtils.hitbox(target))) {
					return null; // target still clipping the spot, wait
				}
				return place;
			}
		}
		return null;
	}

	/** Horizontal neighbour of {@code base} that has solid support and air on top. */
	public static BlockPos adjacentSupported(Minecraft mc, BlockPos base) {
		Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
		for (Direction d : dirs) {
			BlockPos p = base.relative(d);
			BlockState above = mc.level.getBlockState(p);
			BlockState below = mc.level.getBlockState(p.down());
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
	public static boolean safeToDetonate(Minecraft mc, Vec3 blast) {
		if (mc.player == null) return true;
		double d = mc.player.getEyePosition().distanceTo(blast);
		if (d > 3.6) return true;
		return mc.player.getOffhandItem().is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)
				|| mc.player.getMainHandItem().is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING);
	}

	public static boolean isSolidSupport(BlockState st) {
		return !st.isAir() && st.getFluidState().isEmpty()
				&& st.getBlock() != Blocks.FIRE;
	}
}
