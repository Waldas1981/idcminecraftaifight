package com.idcmcpvp.humanpvp.modules;

import net.minecraft.client.KeyMapping;
import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.combat.Defense;
import com.idcmcpvp.humanpvp.combat.Placer;
import com.idcmcpvp.humanpvp.event.CombatEvents;
import com.idcmcpvp.humanpvp.module.Category;
import com.idcmcpvp.humanpvp.module.Module;
import com.idcmcpvp.humanpvp.module.ModuleManager;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class UtilityModules {
	private UtilityModules() {}

	public static void register(ModuleManager mm) {
		mm.add(new LowGroundModule());
		mm.add(new GearCheckModule());
		mm.add(new AutoGappleModule());
		mm.add(new ContainerGuardModule());
		mm.add(new PearlOutModule());
		mm.add(new DigDownModule());
	}

	// ------------------------------------------------------------ low ground

	private enum LG { IDLE, REACT, MOVE }
	private static LG lgState = LG.IDLE;
	private static long lgDeadline;
	private static long lgUntil;
	private static boolean lgBackoff;
	private static long lgCooldown;
	private static final Placer lgPlacer = new Placer();

	public static class LowGroundModule extends Module {
		public LowGroundModule() {
			super("low_ground", "Low Ground",
					"Explosion damage mainly hits the feet - steps down below a crystal blast, or backs off fast.",
				Category.UTILITY);
		}

		@Override
		public void onTick(Minecraft mc) {
			long now = System.nanoTime();

			// scheduled release of the forward key (after walking downhill)
			if (lgDeadline != 0 && Human.past(lgDeadline)) {
				KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
				lgDeadline = 0;
			}

			switch (lgState) {
				case IDLE -> {
					if (!Human.ready(lgCooldown) || mc.gui.screen() != null) return;
					AABB box = new AABB(
							mc.player.getX() - 4.5, mc.player.getY() - 3.0, mc.player.getZ() - 4.5,
							mc.player.getX() + 4.5, mc.player.getY() + 4.5, mc.player.getZ() + 4.5);
					if (mc.level.getEntitiesOfClass(EndCrystal.class, box, e -> true).isEmpty()) return;
					lgState = LG.REACT;
					lgDeadline = 0;
					lgUntil = now + Human.rand(
							HumanPvPClient.config.reactionMin,
							HumanPvPClient.config.reactionMax) * 1_000_000L;
				}
				case REACT -> {
					if (!Human.past(lgUntil)) return;
					// look for a spot one block lower within 2
					BlockPos support = BlockPos.containing(
							mc.player.getX(), mc.player.getY() - 0.01, mc.player.getZ());
					BlockPos lower = null;
					Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
					for (int dist = 1; dist <= 2 && lower == null; dist++) {
						for (Direction d : dirs) {
							BlockPos col = support.relative(d, dist);
							if (mc.level.getBlockState(col).isAir()
									&& Placer.isSolidSupport(mc.level.getBlockState(col.down()))
									&& !col.equals(mc.player.blockPosition())) {
								lower = col;
								break;
							}
						}
					}
					if (lower != null && !HumanPvPClient.utilAim.isActive()
							&& !HumanPvPClient.crystal.busy()) {
						HumanPvPClient.utilAim.lookAt(mc, new Vec3(
								lower.getX() + 0.5, lower.getY() + 0.6, lower.getZ() + 0.5));
						lgBackoff = false;
					} else {
						lgBackoff = true;
					}
					if (lgBackoff) KeyMapping.set(mc.options.keyDown.getDefaultKey(), true);
					lgState = LG.MOVE;
					lgUntil = now + (lgBackoff
							? Human.rand(350, 650) : Human.rand(550, 950)) * 1_000_000L;
				}
				case MOVE -> {
					if (mc.gui.screen() != null) {
						KeyMapping.set(mc.options.keyDown.getDefaultKey(), false);
						KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
						lgState = LG.IDLE;
						lgCooldown = now + Human.rand(1200, 2400) * 1_000_000L;
						return;
					}
					if (!Human.past(lgUntil)) return;
					KeyMapping.set(mc.options.keyDown.getDefaultKey(), false);
					if (!lgBackoff) {
						KeyMapping.set(mc.options.keyUp.getDefaultKey(), true);
						lgDeadline = now + Human.rand(350, 700) * 1_000_000L;
					}
					lgState = LG.IDLE;
					lgCooldown = now + Human.rand(1200, 2400) * 1_000_000L;
				}
			}
		}

		@Override
		public void onDisable(Minecraft mc) {
			lgState = LG.IDLE;
			lgDeadline = 0;
			if (mc.options != null) {
				KeyMapping.set(mc.options.keyDown.getDefaultKey(), false);
				KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
			}
		}
	}

	// ------------------------------------------------------------ gear check

	public static final List<String> warnings = new ArrayList<>();
	private static long gearNext;

	public static class GearCheckModule extends Module {
		public GearCheckModule() {
			super("gear_check", "Gear Check",
					"Warns you when leggings are missing Blast Protection IV, or you have no totems / gapples / pearls / shield.",
				Category.UTILITY);
		}

		@Override
		public void onTick(Minecraft mc) {
			long now = System.nanoTime();
			if (!Human.ready(gearNext)) return;
			gearNext = now + 1_000_000_000L;
			warnings.clear();

			ItemStack legs = mc.player.getItemBySlot(EquipmentSlot.LEGS);
			if (legs.isEmpty()) {
				warnings.add("No leggings - craft Blast Protection IV legs");
			} else if (!hasBlastProtection(legs)) {
				warnings.add("Leggings need Blast Protection IV");
			}
			if (Placer.countInventory(mc, Items.TOTEM_OF_UNDYING) == 0
					&& !mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
				warnings.add("No totems left in inventory");
			}
			if (countGapples(mc) == 0) warnings.add("No golden apples");
			if (Placer.countInventory(mc, Items.ENDER_PEARL) == 0) warnings.add("No ender pearls");
			if (Placer.countInventory(mc, Items.SHIELD) == 0
					&& !mc.player.getOffhandItem().is(Items.SHIELD)) {
				warnings.add("No shield");
			}
		}

		@Override
		public void onDisable(Minecraft mc) {
			warnings.clear();
		}
	}

	private static boolean hasBlastProtection(ItemStack legs) {
		try {
			var registry = Minecraft.getInstance().level.registryAccess()
					.lookupOrThrow(Registries.ENCHANTMENT);
			var blast = registry.get(Identifier.fromNamespaceAndPath("minecraft", "blast_protection"));
			if (blast.isEmpty()) return false;
			return legs.getEnchantments().getLevel(blast.get()) >= 4;
		} catch (Exception ignored) {
			return false;
		}
	}

	private static int countGapples(Minecraft mc) {
		return Placer.countInventory(mc, Items.GOLDEN_APPLE)
				+ Placer.countInventory(mc, Items.ENCHANTED_GOLDEN_APPLE);
	}

	// ----------------------------------------------------------- auto gapple

		private enum GG { IDLE, SWITCH, EATING, BACK }
	private static GG ggState = GG.IDLE;
	private static long ggDeadline;
	private static long ggCooldown;
	private static int ggSlot = -1;
	private static int ggOrig = -1;
	private static boolean ggPressed;
	private static final Placer ggPlacer = new Placer();

	public static class AutoGappleModule extends Module {
		public AutoGappleModule() {
			super("auto_gapple", "Auto Gapple",
					"Eats a golden apple the moment your health + absorption drops to 12 or less.",
				Category.UTILITY);
		}

		@Override
		public void onTick(Minecraft mc) {
			long now = System.nanoTime();
			switch (ggState) {
				case IDLE -> {
					if (!Human.ready(ggCooldown) || mc.gui.screen() != null) return;
					if (HumanPvPClient.crystal.busy() || HumanPvPClient.inv.busy()) return;
					float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
					if (hp > 12f) return;
					if (mc.player.isUsingItem()) return;
					int slot = Placer.findHotbar(mc, Items.GOLDEN_APPLE);
					if (slot < 0) slot = Placer.findHotbar(mc, Items.ENCHANTED_GOLDEN_APPLE);
					if (slot < 0) return;
					Item apple = mc.player.inventoryMenu.getSlot(slot).getItem().getItem();
					if (mc.player.getCooldowns().isOnCooldown(new ItemStack(apple))) return;
					ggSlot = slot;
					ggOrig = mc.player.getInventory().getSelectedSlot() + 36;
					ggState = GG.SWITCH;
					ggDeadline = now + Human.rand(
							HumanPvPClient.config.reactionMin,
							HumanPvPClient.config.reactionMax) * 1_000_000L;
				}
				case SWITCH -> {
					if (mc.gui.screen() != null) { gappleAbort(mc); return; }
					if (!Human.past(ggDeadline)) return;
					if (ggPlacer.ensureSelected(mc, ggSlot)) {
						KeyMapping.set(mc.options.keyUse.getDefaultKey(), true);
						ggPressed = true;
						ggState = GG.EATING;
						ggDeadline = now + Human.rand(1600, 2100) * 1_000_000L;
					}
				}
				case EATING -> {
					if (mc.gui.screen() != null) { gappleAbort(mc); return; }
					boolean done = !mc.player.isUsingItem();
					if (done || Human.past(ggDeadline)) {
						if (ggPressed) {
							KeyMapping.set(mc.options.keyUse.getDefaultKey(), false);
							ggPressed = false;
						}
						ggCooldown = now + Human.rand(2500, 5000) * 1_000_000L;
						ggState = GG.BACK;
					}
				}
				case BACK -> {
					if (ggOrig < 0 || ggPlacer.ensureSelected(mc, ggOrig)) ggState = GG.IDLE;
				}
			}
		}

		private void gappleAbort(Minecraft mc) {
			if (ggPressed) {
				KeyMapping.set(mc.options.keyUse.getDefaultKey(), false);
				ggPressed = false;
			}
			if (ggOrig >= 0) ggPlacer.ensureSelected(mc, ggOrig);
			ggState = GG.IDLE;
			ggCooldown = System.nanoTime() + 2_000_000_000L;
		}

		@Override
		public void onDisable(Minecraft mc) {
			if (ggPressed) {
				KeyMapping.set(mc.options.keyUse.getDefaultKey(), false);
				ggPressed = false;
			}
			ggState = GG.IDLE;
		}
	}

	// -------------------------------------------------------- container guard

	public static class ContainerGuardModule extends Module {
		public ContainerGuardModule() {
			super("container_guard", "Container Guard",
					"Places a chest or anvil on your obsidian so enemies are forced into a GUI instead of placing crystals.",
				Category.UTILITY);
		}

		@Override
		public void onTick(Minecraft mc) {
			Defense.tick(mc, Defense.Cover.CONTAINER);
		}
	}

	// ------------------------------------------------------------- pearl out

	private enum PO { IDLE, SWITCH, AIM, THROW, RUN }
	private static PO poState = PO.IDLE;
	private static long poDeadline;
	private static long poCooldown;
	private static int poSlot = -1;
	private static int poOrig = -1;
	private static boolean poRunning;
	private static final Placer poPlacer = new Placer();

	public static class PearlOutModule extends Module {
		public PearlOutModule() {
			super("pearl_out", "Pearl Out",
					"Throws a pearl away and runs when your totem pops or you drop below 7 hearts.",
				Category.UTILITY);
		}

		@Override
		public void onTick(Minecraft mc) {
			long now = System.nanoTime();
			switch (poState) {
				case IDLE -> {
					if (!Human.ready(poCooldown) || mc.gui.screen() != null) return;
					if (HumanPvPClient.crystal.busy() || HumanPvPClient.inv.busy()) return;
					boolean popped = CombatEvents.selfPoppedRecently(2_500_000_000L);
					float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
					if (!popped && hp > 7f) return;
					if (mc.player.getCooldowns().isOnCooldown(new ItemStack(Items.ENDER_PEARL))) return;
					int slot = Placer.findHotbar(mc, Items.ENDER_PEARL);
					if (slot < 0) return;
					poSlot = slot;
					poOrig = mc.player.getInventory().getSelectedSlot() + 36;
					poState = PO.SWITCH;
					poDeadline = now + Human.rand(50, 150) * 1_000_000L;
				}
				case SWITCH -> {
					if (mc.gui.screen() != null) { pearlAbort(mc); return; }
					if (!Human.past(poDeadline)) return;
					if (poPlacer.ensureSelected(mc, poSlot)) {
						// face away from the threat, slightly up
						net.minecraft.world.entity.player.Player target =
								com.idcmcpvp.humanpvp.util.TargetUtils.find(mc, 16);
						float yaw = mc.player.getYRot();
						if (target != null) {
							double dx = target.getX() - mc.player.getX();
							double dz = target.getZ() - mc.player.getZ();
							yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)) + 180f;
						} else {
							yaw += Human.rand(-50, 50);
						}
						float pitch = -Human.rand(10, 24); // look slightly up
						double pr = Math.toRadians(pitch);
						double yr = Math.toRadians(yaw);
						double cp = Math.cos(pr);
						Vec3 dir = new Vec3(-Math.sin(yr) * cp, -Math.sin(pr), Math.cos(yr) * cp);
						HumanPvPClient.utilAim.lookAt(mc, mc.player.getEyePosition().add(dir.multiply(6)));
						poState = PO.AIM;
					}
				}
				case AIM -> {
					if (mc.gui.screen() != null) { pearlAbort(mc); return; }
					if (HumanPvPClient.utilAim.isActive()) return;
					Placer.useItem(mc, InteractionHand.MAIN_HAND);
					poState = PO.THROW;
					poDeadline = now + Human.rand(250, 500) * 1_000_000L;
				}
				case THROW -> {
					if (!Human.past(poDeadline)) return;
					KeyMapping.set(mc.options.keyUp.getDefaultKey(), true);
					mc.player.setSprinting(true);
					poRunning = true;
					poState = PO.RUN;
					poDeadline = now + Human.rand(600, 1100) * 1_000_000L;
				}
				case RUN -> {
					if (!Human.past(poDeadline)) return;
					if (poRunning) {
						KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
						poRunning = false;
					}
					poCooldown = now + Human.rand(3500, 6000) * 1_000_000L;
					poState = PO.IDLE;
				}
			}
		}

		private void pearlAbort(Minecraft mc) {
			if (poRunning) {
				KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
				poRunning = false;
			}
			if (poOrig >= 0) poPlacer.ensureSelected(mc, poOrig);
			poState = PO.IDLE;
			poCooldown = System.nanoTime() + 2_000_000_000L;
		}

		@Override
		public void onDisable(Minecraft mc) {
			if (poRunning) {
				KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
				poRunning = false;
			}
			poState = PO.IDLE;
		}
	}

	// -------------------------------------------------------------- dig down

	private static boolean digging;
	private static BlockPos digPos;
	private static long digUntil;

	public static class DigDownModule extends Module {
		public DigDownModule() {
			super("dig_down", "Dig Down",
					"Digs one block under your feet when a crystal lands next to you so the blast passes above you.",
				Category.UTILITY);
		}

		@Override
		public void onTick(Minecraft mc) {
			if (mc.gameMode == null) return;
			long now = System.nanoTime();

			if (digging) {
				if (digPos == null || mc.gui.screen() != null) { stopDig(mc); return; }
				BlockState state = mc.level.getBlockState(digPos);
				if (state.isAir()) {
					stopDig(mc);
					return;
				}
				if (now > digUntil) {
					stopDig(mc);
					return;
				}
				mc.gameMode.continueDestroyBlock(digPos, Direction.UP);
				return;
			}
			if (mc.gui.screen() != null) return;

			AABB box = new AABB(
					mc.player.getX() - 3.5, mc.player.getY() - 3.0, mc.player.getZ() - 3.5,
					mc.player.getX() + 3.5, mc.player.getY() + 4.0, mc.player.getZ() + 3.5);
			if (mc.level.getEntitiesOfClass(EndCrystal.class, box, e -> true).isEmpty()) return;

			BlockPos support = BlockPos.containing(
					mc.player.getX(), mc.player.getY() - 0.01, mc.player.getZ());
			BlockState st = mc.level.getBlockState(support);
			if (st.isAir() || !st.getFluidState().isEmpty()) return;
			if (st.getBlock() == Blocks.OBSIDIAN || st.getBlock() == Blocks.BEDROCK) return;

			if (mc.gameMode.startDestroyBlock(support, Direction.UP)) {
				digging = true;
				digPos = support;
				digUntil = now + Human.rand(4000, 9000) * 1_000_000L;
			}
		}

		private void stopDig(Minecraft mc) {
			digging = false;
			digPos = null;
			if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
		}

		@Override
		public void onDisable(Minecraft mc) {
			if (digging) stopDig(mc);
		}
	}
}
