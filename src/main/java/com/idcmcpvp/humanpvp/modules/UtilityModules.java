package com.idcmcpvp.humanpvp.modules;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.combat.Defense;
import com.idcmcpvp.humanpvp.combat.Placer;
import com.idcmcpvp.humanpvp.event.CombatEvents;
import com.idcmcpvp.humanpvp.module.Category;
import com.idcmcpvp.humanpvp.module.Module;
import com.idcmcpvp.humanpvp.module.ModuleManager;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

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
		public void onTick(MinecraftClient mc) {
			long now = System.nanoTime();

			// scheduled release of the forward key (after walking downhill)
			if (lgDeadline != 0 && Human.past(lgDeadline)) {
				mc.options.forwardKey.setPressed(false);
				lgDeadline = 0;
			}

			switch (lgState) {
				case IDLE -> {
					if (!Human.ready(lgCooldown) || mc.currentScreen != null) return;
					Box box = new Box(
							mc.player.getX() - 4.5, mc.player.getY() - 3.0, mc.player.getZ() - 4.5,
							mc.player.getX() + 4.5, mc.player.getY() + 4.5, mc.player.getZ() + 4.5);
					if (mc.world.getEntitiesByClass(EndCrystalEntity.class, box, e -> true).isEmpty()) return;
					lgState = LG.REACT;
					lgDeadline = 0;
					lgUntil = now + Human.rand(
							HumanPvPClient.config.reactionMin,
							HumanPvPClient.config.reactionMax) * 1_000_000L;
				}
				case REACT -> {
					if (!Human.past(lgUntil)) return;
					// look for a spot one block lower within 2
					BlockPos support = BlockPos.ofFloored(
							mc.player.getX(), mc.player.getY() - 0.01, mc.player.getZ());
					BlockPos lower = null;
					Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
					for (int dist = 1; dist <= 2 && lower == null; dist++) {
						for (Direction d : dirs) {
							BlockPos col = support.offset(d, dist);
							if (mc.world.getBlockState(col).isAir()
									&& Placer.isSolidSupport(mc.world.getBlockState(col.down()))
									&& !col.equals(mc.player.getBlockPos())) {
								lower = col;
								break;
							}
						}
					}
					if (lower != null && !HumanPvPClient.utilAim.isActive()
							&& !HumanPvPClient.crystal.busy()) {
						HumanPvPClient.utilAim.lookAt(mc, new Vec3d(
								lower.getX() + 0.5, lower.getY() + 0.6, lower.getZ() + 0.5));
						lgBackoff = false;
					} else {
						lgBackoff = true;
					}
					if (lgBackoff) mc.options.backKey.setPressed(true);
					lgState = LG.MOVE;
					lgUntil = now + (lgBackoff
							? Human.rand(350, 650) : Human.rand(550, 950)) * 1_000_000L;
				}
				case MOVE -> {
					if (mc.currentScreen != null) {
						mc.options.backKey.setPressed(false);
						mc.options.forwardKey.setPressed(false);
						lgState = LG.IDLE;
						lgCooldown = now + Human.rand(1200, 2400) * 1_000_000L;
						return;
					}
					if (!Human.past(lgUntil)) return;
					mc.options.backKey.setPressed(false);
					if (!lgBackoff) {
						mc.options.forwardKey.setPressed(true);
						lgDeadline = now + Human.rand(350, 700) * 1_000_000L;
					}
					lgState = LG.IDLE;
					lgCooldown = now + Human.rand(1200, 2400) * 1_000_000L;
				}
				case IDLE -> {}
			}
		}

		@Override
		public void onDisable(MinecraftClient mc) {
			lgState = LG.IDLE;
			lgDeadline = 0;
			if (mc.options != null) {
				mc.options.backKey.setPressed(false);
				mc.options.forwardKey.setPressed(false);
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
		public void onTick(MinecraftClient mc) {
			long now = System.nanoTime();
			if (!Human.ready(gearNext)) return;
			gearNext = now + 1_000_000_000L;
			warnings.clear();

			ItemStack legs = mc.player.getEquippedStack(EquipmentSlot.LEGGINGS);
			if (legs.isEmpty()) {
				warnings.add("No leggings - craft Blast Protection IV legs");
			} else if (!hasBlastProtection(legs)) {
				warnings.add("Leggings need Blast Protection IV");
			}
			if (Placer.countInventory(mc, Items.TOTEM_OF_UNDYING) == 0
					&& !mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
				warnings.add("No totems left in inventory");
			}
			if (countGapples(mc) == 0) warnings.add("No golden apples");
			if (Placer.countInventory(mc, Items.ENDER_PEARL) == 0) warnings.add("No ender pearls");
			if (Placer.countInventory(mc, Items.SHIELD) == 0
					&& !mc.player.getOffHandStack().isOf(Items.SHIELD)) {
				warnings.add("No shield");
			}
		}

		@Override
		public void onDisable(MinecraftClient mc) {
			warnings.clear();
		}
	}

	private static boolean hasBlastProtection(ItemStack legs) {
		try {
			ItemEnchantmentsComponent comp = EnchantmentHelper.getEnchantments(legs);
			for (RegistryEntry<Enchantment> entry : comp.getEnchantments()) {
				int lvl = comp.getLevel(entry);
				if (lvl < 4) continue;
				String name = entry.value().getName(entry, lvl).getString()
						.toLowerCase(Locale.ROOT);
				if (name.contains("blast")) return true;
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	private static int countGapples(MinecraftClient mc) {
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
		public void onTick(MinecraftClient mc) {
			long now = System.nanoTime();
			switch (ggState) {
				case IDLE -> {
					if (!Human.ready(ggCooldown) || mc.currentScreen != null) return;
					if (HumanPvPClient.crystal.busy() || HumanPvPClient.inv.busy()) return;
					float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
					if (hp > 12f) return;
					if (mc.player.isUsingItem()) return;
					int slot = Placer.findHotbar(mc, Items.GOLDEN_APPLE);
					if (slot < 0) slot = Placer.findHotbar(mc, Items.ENCHANTED_GOLDEN_APPLE);
					if (slot < 0) return;
					Item apple = mc.player.playerScreenHandler.getSlot(slot).getStack().getItem();
					if (mc.player.getItemCooldownManager().isCoolingDown(apple)) return;
					ggSlot = slot;
					ggOrig = mc.player.getInventory().selectedSlot + 36;
					ggState = GG.SWITCH;
					ggDeadline = now + Human.rand(
							HumanPvPClient.config.reactionMin,
							HumanPvPClient.config.reactionMax) * 1_000_000L;
				}
				case SWITCH -> {
					if (mc.currentScreen != null) { gappleAbort(mc); return; }
					if (!Human.past(ggDeadline)) return;
					if (ggPlacer.ensureSelected(mc, ggSlot)) {
						mc.options.useKey.setPressed(true);
						ggPressed = true;
						ggState = GG.EATING;
						ggDeadline = now + Human.rand(1600, 2100) * 1_000_000L;
					}
				}
				case EATING -> {
					if (mc.currentScreen != null) { gappleAbort(mc); return; }
					boolean done = !mc.player.isUsingItem();
					if (done || Human.past(ggDeadline)) {
						if (ggPressed) {
							mc.options.useKey.setPressed(false);
							ggPressed = false;
						}
						ggCooldown = now + Human.rand(2500, 5000) * 1_000_000L;
						ggState = GG.BACK;
					}
				}
				case BACK -> {
					if (ggOrig < 0 || ggPlacer.ensureSelected(mc, ggOrig)) ggState = GG.IDLE;
				}
				case IDLE -> {}
			}
		}

		private void gappleAbort(MinecraftClient mc) {
			if (ggPressed) {
				mc.options.useKey.setPressed(false);
				ggPressed = false;
			}
			if (ggOrig >= 0) ggPlacer.ensureSelected(mc, ggOrig);
			ggState = GG.IDLE;
			ggCooldown = System.nanoTime() + 2_000_000_000L;
		}

		@Override
		public void onDisable(MinecraftClient mc) {
			if (ggPressed) {
				mc.options.useKey.setPressed(false);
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
		public void onTick(MinecraftClient mc) {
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
		public void onTick(MinecraftClient mc) {
			long now = System.nanoTime();
			switch (poState) {
				case IDLE -> {
					if (!Human.ready(poCooldown) || mc.currentScreen != null) return;
					if (HumanPvPClient.crystal.busy() || HumanPvPClient.inv.busy()) return;
					boolean popped = CombatEvents.selfPoppedRecently(2_500_000_000L);
					float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
					if (!popped && hp > 7f) return;
					if (mc.player.getItemCooldownManager().isCoolingDown(Items.ENDER_PEARL)) return;
					int slot = Placer.findHotbar(mc, Items.ENDER_PEARL);
					if (slot < 0) return;
					poSlot = slot;
					poOrig = mc.player.getInventory().selectedSlot + 36;
					poState = PO.SWITCH;
					poDeadline = now + Human.rand(50, 150) * 1_000_000L;
				}
				case SWITCH -> {
					if (mc.currentScreen != null) { pearlAbort(mc); return; }
					if (!Human.past(poDeadline)) return;
					if (poPlacer.ensureSelected(mc, poSlot)) {
						// face away from the threat, slightly up
						net.minecraft.entity.player.PlayerEntity target =
								com.idcmcpvp.humanpvp.util.TargetUtils.find(mc, 16);
						float yaw = mc.player.getYaw();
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
						Vec3d dir = new Vec3d(-Math.sin(yr) * cp, -Math.sin(pr), Math.cos(yr) * cp);
						HumanPvPClient.utilAim.lookAt(mc, mc.player.getEyePos().add(dir.multiply(6)));
						poState = PO.AIM;
					}
				}
				case AIM -> {
					if (mc.currentScreen != null) { pearlAbort(mc); return; }
					if (HumanPvPClient.utilAim.isActive()) return;
					Placer.useItem(mc, Hand.MAIN_HAND);
					poState = PO.THROW;
					poDeadline = now + Human.rand(250, 500) * 1_000_000L;
				}
				case THROW -> {
					if (!Human.past(poDeadline)) return;
					mc.options.forwardKey.setPressed(true);
					mc.player.setSprinting(true);
					poRunning = true;
					poState = PO.RUN;
					poDeadline = now + Human.rand(600, 1100) * 1_000_000L;
				}
				case RUN -> {
					if (!Human.past(poDeadline)) return;
					if (poRunning) {
						mc.options.forwardKey.setPressed(false);
						poRunning = false;
					}
					poCooldown = now + Human.rand(3500, 6000) * 1_000_000L;
					poState = PO.IDLE;
				}
				case IDLE -> {}
			}
		}

		private void pearlAbort(MinecraftClient mc) {
			if (poRunning) {
				mc.options.forwardKey.setPressed(false);
				poRunning = false;
			}
			if (poOrig >= 0) poPlacer.ensureSelected(mc, poOrig);
			poState = PO.IDLE;
			poCooldown = System.nanoTime() + 2_000_000_000L;
		}

		@Override
		public void onDisable(MinecraftClient mc) {
			if (poRunning) {
				mc.options.forwardKey.setPressed(false);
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
		public void onTick(MinecraftClient mc) {
			if (mc.interactionManager == null) return;
			long now = System.nanoTime();

			if (digging) {
				if (digPos == null || mc.currentScreen != null) { stopDig(mc); return; }
				BlockState state = mc.world.getBlockState(digPos);
				if (state.isAir()) {
					stopDig(mc);
					return;
				}
				if (now > digUntil) {
					stopDig(mc);
					return;
				}
				mc.interactionManager.updateBlockBreakingProgress(digPos, Direction.UP);
				return;
			}
			if (mc.currentScreen != null) return;

			Box box = new Box(
					mc.player.getX() - 3.5, mc.player.getY() - 3.0, mc.player.getZ() - 3.5,
					mc.player.getX() + 3.5, mc.player.getY() + 4.0, mc.player.getZ() + 3.5);
			if (mc.world.getEntitiesByClass(EndCrystalEntity.class, box, e -> true).isEmpty()) return;

			BlockPos support = BlockPos.ofFloored(
					mc.player.getX(), mc.player.getY() - 0.01, mc.player.getZ());
			BlockState st = mc.world.getBlockState(support);
			if (st.isAir() || !st.getFluidState().isEmpty()) return;
			if (st.getBlock() == Blocks.OBSIDIAN || st.getBlock() == Blocks.BEDROCK) return;

			if (mc.interactionManager.attackBlock(support, Direction.UP)) {
				digging = true;
				digPos = support;
				digUntil = now + Human.rand(4000, 9000) * 1_000_000L;
			}
		}

		private void stopDig(MinecraftClient mc) {
			digging = false;
			digPos = null;
			if (mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
		}

		@Override
		public void onDisable(MinecraftClient mc) {
			if (digging) stopDig(mc);
		}
	}
}
