package com.idcmcpvp.humanpvp.combat;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.event.CombatEvents;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;

/**
 * Makes inventory moves look like a real player: opens the inventory screen,
 * waits, moves the cursor in two clicks with human pauses, closes again.
 * Used for retoteming (offhand) and double handing (main hand).
 */
public final class InvRoutine {

	private enum State { IDLE, REACT, OPEN_WAIT, CLICK_SRC, CLICK_DST, CLICK_RETURN, CLOSE_WAIT }

	private State state = State.IDLE;
	private long deadline;
	private boolean weOpened;
	private int srcSlot = -1;
	private int dstSlot = -1;
	private String status = "";
	private boolean wantMainHand; // false = offhand
	private int retries;

	public String status() {
		return status;
	}

	public boolean busy() {
		return state != State.IDLE;
	}

	public void reset() {
		state = State.IDLE;
		status = "";
	}

	/** Kick off a routine if needed. Priority: offhand totem first. */
	public void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.gameMode == null) {
			reset();
			return;
		}

		if (state == State.IDLE) {
			boolean wantOff = HumanPvPClient.modules.isEnabled("retoteming")
					&& !mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
					&& Placer.findInventory(mc, Items.TOTEM_OF_UNDYING) >= 0;

			boolean wantMain = false;
			if (!wantOff && HumanPvPClient.modules.isEnabled("double_handing")) {
				boolean offTotem = mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
				boolean mainTotem = mc.player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
				boolean mainEmpty = mc.player.getMainHandItem().isEmpty();
				wantMain = offTotem && mainEmpty && !mainTotem
						&& Placer.findInventory(mc, Items.TOTEM_OF_UNDYING) >= 0;
			}

			if (!wantOff && !wantMain) return;
			if (mc.gui.screen() != null && !(mc.gui.screen() instanceof InventoryScreen)) return;

			wantMainHand = wantMain;
			retries = 0;
			// reaction: noticing the totem is gone (faster mid-fight)
			boolean inFight = CombatEvents.recentlyDamaged(3_000_000_000L)
					|| CombatEvents.selfPoppedRecently(5_000_000_000L);
			int rMin = HumanPvPClient.config.reactionMin;
			int rMax = HumanPvPClient.config.reactionMax;
			if (inFight) {
				rMin = Math.max(30, rMin * 2 / 3);
				rMax = Math.max(60, rMax * 2 / 3);
			}
			deadline = Human.deadline(rMin, rMax);
			state = State.REACT;
			status = "reaching for totem";
			return;
		}

		switch (state) {
			case REACT -> {
				if (Human.past(deadline)) {
					if (mc.gui.screen() instanceof InventoryScreen) {
						weOpened = false;
						state = State.OPEN_WAIT;
						deadline = Human.deadline(
								HumanPvPClient.config.placeMin,
								HumanPvPClient.config.placeMax);
					} else if (mc.gui.screen() == null) {
						mc.gui.setScreen(new InventoryScreen(mc.player));
						weOpened = true;
						status = "opening inventory";
						state = State.OPEN_WAIT;
						deadline = Human.deadline(
								HumanPvPClient.config.placeMin,
								HumanPvPClient.config.placeMax);
					} else {
						// some other screen is open - wait for it to close
						deadline = Human.deadline(200, 450);
					}
				}
			}

			case OPEN_WAIT -> {
				if (!(mc.gui.screen() instanceof InventoryScreen)) {
					// player closed it mid-routine
					abort(mc);
					return;
				}
				if (Human.past(deadline)) {
					srcSlot = findTotemSlot(mc);
					dstSlot = wantMainHand ? mainHandSlot(mc) : Placer.OFFHAND_SLOT;
					if (srcSlot < 0 || dstSlot < 0) {
						abort(mc);
						return;
					}
					if (srcSlot == dstSlot) {
						finish(mc);
						return;
					}
					status = wantMainHand ? "moving totem to hand" : "moving totem to offhand";
					// small "move mouse to the item" pause
					deadline = Human.deadline(
							HumanPvPClient.config.switchMin,
							HumanPvPClient.config.switchMax);
					state = State.CLICK_SRC;
				}
			}

			case CLICK_SRC -> {
				if (!(mc.gui.screen() instanceof InventoryScreen)) {
					abort(mc);
					return;
				}
				if (Human.past(deadline)) {
					InventoryMenu h = mc.player.inventoryMenu;
					Slot s = h.getSlot(srcSlot);
					if (s.getItem().isEmpty() || !s.getItem().is(Items.TOTEM_OF_UNDYING)) {
						abort(mc);
						return;
					}
					if (!h.getCarried().isEmpty()) {
						// something already on the cursor - put it back first
						Placer.click(mc, srcSlot, 0);
						abort(mc);
						return;
					}
					Placer.click(mc, srcSlot, 0); // pick up
					deadline = Human.deadline(
							HumanPvPClient.config.breakMin,
							HumanPvPClient.config.breakMax);
					state = State.CLICK_DST;
				}
			}

			case CLICK_DST -> {
				if (!(mc.gui.screen() instanceof InventoryScreen)) {
					abort(mc);
					return;
				}
				if (Human.past(deadline)) {
					if (mc.player.inventoryMenu.getCarried().isEmpty()) {
						abort(mc);
						return;
					}
					Placer.click(mc, dstSlot, 0); // drop into slot (swaps if occupied)
					deadline = Human.deadline(
							HumanPvPClient.config.breakMin,
							HumanPvPClient.config.breakMax);
					if (mc.player.inventoryMenu.getCarried().isEmpty()) {
						status = "done";
						state = State.CLOSE_WAIT;
					} else {
						status = "tidying up";
						state = State.CLICK_RETURN;
					}
				}
			}

			case CLICK_RETURN -> {
				if (!(mc.gui.screen() instanceof InventoryScreen)) {
					abort(mc);
					return;
				}
				if (Human.past(deadline)) {
					if (!mc.player.inventoryMenu.getCarried().isEmpty()) {
						Placer.click(mc, srcSlot, 0); // put the swapped item back
					}
					status = "done";
					deadline = Human.deadline(
							HumanPvPClient.config.switchMin,
							HumanPvPClient.config.switchMax);
					state = State.CLOSE_WAIT;
				}
			}

			case CLOSE_WAIT -> {
				if (!(mc.gui.screen() instanceof InventoryScreen)) {
					// already closed somehow, still finish cleanly
					finish(mc);
					return;
				}
				if (Human.past(deadline)) {
					finish(mc);
				}
			}

			case IDLE -> {}
		}
	}

	private int findTotemSlot(Minecraft mc) {
		// prefer a totem outside the destination (offhand=45, mainhand=selected)
		int dst = wantMainHand ? mainHandSlot(mc) : Placer.OFFHAND_SLOT;
		InventoryMenu h = mc.player.inventoryMenu;
		int fallback = -1;
		for (int i = 9; i <= 44; i++) {
			if (i == dst) continue;
			Slot s = h.getSlot(i);
			if (s.getItem().is(Items.TOTEM_OF_UNDYING)) {
				// main hand destination is a hotbar slot - don't take from it anyway
				return i;
			}
			if (fallback < 0 && s.getItem().is(Items.TOTEM_OF_UNDYING)) fallback = i;
		}
		return fallback;
	}

	private int mainHandSlot(Minecraft mc) {
		return 36 + mc.player.getInventory().getSelectedSlot();
	}

	private void finish(Minecraft mc) {
		if (weOpened && mc.gui.screen() instanceof InventoryScreen) {
			mc.gui.setScreen(null);
		}
		weOpened = false;
		state = State.IDLE;
		status = "";
		retries = 0;
	}

	private void abort(Minecraft mc) {
		if (++retries > 3) {
			finish(mc);
			return;
		}
		if (weOpened && mc.gui.screen() instanceof InventoryScreen) {
			mc.gui.setScreen(null);
		}
		weOpened = false;
		state = State.IDLE;
		status = "";
	}
}
