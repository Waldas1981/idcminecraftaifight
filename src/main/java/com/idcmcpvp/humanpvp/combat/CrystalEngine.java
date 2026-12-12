package com.idcmcpvp.humanpvp.combat;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.config.Config;
import com.idcmcpvp.humanpvp.event.CombatEvents;
import com.idcmcpvp.humanpvp.modules.AdvancedModules;
import com.idcmcpvp.humanpvp.modules.CrystalModules;
import com.idcmcpvp.humanpvp.util.Human;
import com.idcmcpvp.humanpvp.util.TargetUtils;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sequenced, human paced crystal / anchor routines.
 * Everything waits randomised delays, turns the camera smoothly and switches
 * hotbar slots the way a real player would - never in a single tick.
 */
public final class CrystalEngine {

	public enum Kind {
		HITCRYSTAL, DTAP, BUTTERFLY, FACEPLACE, LEDGING, CHAIN,
		RAINBOW_ANCHOR, DOUBLE_ANCHOR, TH3BES
	}

	private enum Pos { UNDER, FACE, LEDGE }

	private enum Stage {
		IDLE, START_WAIT,
		BLOCK_SELECT, BLOCK_AIM, BLOCK_WAIT,
		AUX_SELECT, AUX_AIM, AUX_USE, AUX_WAIT,
		SHIELD_SELECT, SHIELD_AIM, SHIELD_WAIT,
		DET_SELECT, DET_AIM, DET_USE, DET_WAIT,
		CRYS_SELECT, CRYS_AIM, CRYS_WAIT,
		BREAK_FIND, BREAK_AIM, BREAK_DO, BREAK_WAIT,
		ANCHOR_FINISH,
		RESTORE
	}

	private Stage stage = Stage.IDLE;
	private Kind kind;
	private PlayerEntity target;
	private long waitDeadline;
	private long nextReadyAttack;
	private long nextReadyContinuous;

	private int blocksPlaced;
	private int crystalsDone;
	private int blockTarget;
	private int crystalTarget;
	private int retries;

	private BlockPos placePos;
	private BlockPos anchorCell; // cell holding the respawn anchor (may differ from placePos)
	private BlockPos against;
	private Direction face;
	private EndCrystalEntity crystal;
	private int origSlot = -1;
	private float savedYaw, savedPitch;
	private boolean aiming;
	private int unsafeTicks;
	private int placeFails;
	private long routineStart;
	private String status = "";

	private final AimManager aim = new AimManager();
	private final Placer placer = new Placer();
	private final Map<Kind, Long> kindCooldown = new HashMap<>();

	public String status() {
		return status;
	}

	public boolean busy() {
		return stage != Stage.IDLE;
	}

	public void reset() {
		stage = Stage.IDLE;
		aim.cancel();
		placer.reset();
		status = "";
	}

	// ------------------------------------------------------------------ tick

	public void tick(MinecraftClient mc) {
		if (mc.player == null || mc.world == null || mc.interactionManager == null) {
			reset();
			return;
		}
		aim.tick(mc);

		if (stage == Stage.IDLE) {
			maybeStart(mc);
			return;
		}

		// abort conditions
		if (mc.currentScreen != null
				|| !mc.player.isAlive()
				|| target == null
				|| !target.isAlive()
				|| target.distanceTo(mc.player) > HumanPvPClient.config.crystalRange + 2.0) {
			status = "";
			startRestore(mc);
			return;
		}

		Config cfg = HumanPvPClient.config;

		switch (stage) {
			case START_WAIT -> {
				if (Human.past(waitDeadline)) next(mc, Stage.BLOCK_SELECT);
			}

			// ---- place obsidian / anchor / second block ----
			case BLOCK_SELECT -> {
				Item mat = blockItem(mc);
				int slot = Placer.findHotbar(mc, mat);
				if (slot < 0) {
					fail(mc, "need " + nameOf(mat) + " in hotbar");
					return;
				}
				if (placer.ensureSelected(mc, slot)) {
					if (placePos == null) {
						placePos = computePlacePos(mc);
						if (placePos == null) {
							if (++retries > 16) {
								fail(mc, "no spot");
								return;
							}
							waitDeadline = Human.deadline(50, 120);
							stage = Stage.BLOCK_AIM; // reuse as "wait then recompute"
							aiming = false;
							status = "finding spot";
							return;
						}
					}
					if (against == null) {
						resolveAgainst(mc);
						if (against == null) {
							placePos = null;
							if (++retries > 16) {
								fail(mc, "no support");
								return;
							}
							waitDeadline = Human.deadline(50, 120);
							stage = Stage.BLOCK_AIM;
							aiming = false;
							return;
						}
					}
					status = "turning";
					retries = 0;
					aim.lookAt(mc, faceCenter(against, face));
					aiming = true;
					stage = Stage.BLOCK_AIM;
				}
			}

			case BLOCK_AIM -> {
				if (!aiming) {
					// retry timer from BLOCK_SELECT expired
					if (Human.past(waitDeadline)) {
						stage = Stage.BLOCK_SELECT;
					}
					return;
				}
				if (aim.isActive()) return;
				boolean ok = Placer.placeBlock(mc, against, face, faceCenter(against, face));
				if (!ok) {
					if (++placeFails <= 3) {
						placePos = null;
						against = null;
						waitDeadline = Human.deadline(60, 160);
						stage = Stage.BLOCK_SELECT;
						return;
					}
					fail(mc, "can't place block");
					return;
				}
				waitDeadline = Human.deadline(cfg.placeMin, cfg.placeMax);
				stage = Stage.BLOCK_WAIT;
			}

			case BLOCK_WAIT -> {
				if (Human.past(waitDeadline)) {
					blocksPlaced++;
					if (usesAnchor()) {
						anchorCell = placePos;
						stage = Stage.AUX_SELECT;
					} else {
						stage = Stage.CRYS_SELECT;
					}
				}
			}

			// ---- charge the anchor with glowstone ----
			case AUX_SELECT -> {
				int slot = Placer.findHotbar(mc, Items.GLOWSTONE);
				if (slot < 0) {
					fail(mc, "need glowstone in hotbar");
					return;
				}
				if (anchorCell == null) anchorCell = placePos;
				if (placer.ensureSelected(mc, slot)) {
					aim.lookAt(mc, faceCenter(anchorCell, Direction.UP));
					stage = Stage.AUX_AIM;
				}
			}
			case AUX_AIM -> {
				if (aim.isActive()) return;
				Placer.placeBlock(mc, anchorCell, Direction.UP, faceCenter(anchorCell, Direction.UP));
				waitDeadline = Human.deadline(cfg.placeMin, cfg.placeMax);
				stage = Stage.AUX_WAIT;
			}
			case AUX_WAIT -> {
				if (Human.past(waitDeadline)) {
					if (AdvancedModules.enabled("safe_anchor")) {
						stage = Stage.SHIELD_SELECT;
					} else {
						stage = Stage.DET_SELECT;
					}
				}
			}

			// ---- safe anchor: block between us and the anchor ----
			case SHIELD_SELECT -> {
				Item mat = Items.OBSIDIAN; // any solid works as a blast shield
				int slot = Placer.findHotbar(mc, mat);
				if (slot < 0) {
					stage = Stage.DET_SELECT;
					return;
				}
				BlockPos shieldCell = shieldCell(mc);
				if (shieldCell == null) {
					stage = Stage.DET_SELECT;
					return;
				}
				if (placer.ensureSelected(mc, slot)) {
					// place against the anchor's side face
					Direction toShield = dirBetween(anchorCell, shieldCell);
					if (toShield == null) {
						stage = Stage.DET_SELECT;
						return;
					}
					against = anchorCell;
					face = toShield;
					aim.lookAt(mc, faceCenter(against, face));
					stage = Stage.SHIELD_AIM;
				}
			}
			case SHIELD_AIM -> {
				if (aim.isActive()) return;
				Placer.placeBlock(mc, against, face, faceCenter(against, face));
				against = null;
				waitDeadline = Human.deadline(cfg.placeMin, cfg.placeMax);
				stage = Stage.SHIELD_WAIT;
			}
			case SHIELD_WAIT -> {
				if (Human.past(waitDeadline)) stage = Stage.DET_SELECT;
			}

			// ---- right click the charged anchor to detonate ----
			case DET_SELECT -> {
				int slot = nonGlowstoneHotbar(mc);
				if (slot < 0) {
					fail(mc, "no item to detonate with");
					return;
				}
				if (placer.ensureSelected(mc, slot)) {
					aim.lookAt(mc, faceCenter(anchorCell, Direction.UP));
					stage = Stage.DET_AIM;
				}
			}
			case DET_AIM -> {
				if (aim.isActive()) return;
				// must not be holding glowstone or it just charges again
				if (mc.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
					stage = Stage.DET_SELECT;
					return;
				}
				Vec3d blast = new Vec3d(
						anchorCell.getX() + 0.5, anchorCell.getY() + 0.5, anchorCell.getZ() + 0.5);
				if (!Placer.safeToDetonate(mc, blast)) {
					status = "waiting (no totem)";
					if (++unsafeTicks > 70) {
						unsafeTicks = 0;
						fail(mc, "unsafe, backing off");
					}
					return;
				}
				unsafeTicks = 0;
				Placer.placeBlock(mc, anchorCell, Direction.UP, faceCenter(anchorCell, Direction.UP));
				waitDeadline = Human.deadline(cfg.breakMin, cfg.breakMax);
				stage = Stage.DET_WAIT;
			}
			case DET_WAIT -> {
				if (Human.past(waitDeadline)) {
					crystalsDone++; // one anchor cycle counts as a "hit"
					if (blocksPlaced < blockTarget) {
						placePos = null;
						anchorCell = null;
						against = null;
						stage = Stage.BLOCK_SELECT;
					} else {
						finishOrRestore(mc);
					}
				}
			}

			// ---- place the end crystal ----
			case CRYS_SELECT -> {
				int slot = Placer.findHotbar(mc, Items.END_CRYSTAL);
				if (slot < 0) {
					fail(mc, "need end crystals in hotbar");
					return;
				}
				if (placePos == null) {
					fail(mc, "lost obsidian");
					return;
				}
				if (placer.ensureSelected(mc, slot)) {
					aim.lookAt(mc, faceCenter(placePos, Direction.UP));
					stage = Stage.CRYS_AIM;
				}
			}
			case CRYS_AIM -> {
				if (aim.isActive()) return;
				Placer.placeBlock(mc, placePos, Direction.UP, faceCenter(placePos, Direction.UP));
				waitDeadline = Human.deadline(cfg.breakMin, cfg.breakMax);
				stage = Stage.CRYS_WAIT;
			}
			case CRYS_WAIT -> {
				if (Human.past(waitDeadline)) {
					retries = 0;
					stage = Stage.BREAK_FIND;
				}
			}

			// ---- find + break the crystal ----
			case BREAK_FIND -> {
				if (placePos == null) {
					fail(mc, "lost obsidian");
					return;
				}
				crystal = findCrystal(mc, placePos);
				if (crystal == null) {
					if (++retries > 14) {
						fail(mc, "crystal missing");
						return;
					}
					return; // retry next tick (~50ms each)
				}
				aim.lookAt(mc, TargetUtils.center(crystal));
				stage = Stage.BREAK_AIM;
			}
			case BREAK_AIM -> {
				if (crystal == null || !crystal.isAlive()) {
					retries = 0;
					stage = Stage.BREAK_FIND;
					return;
				}
				if (aim.isActive()) return;
				Vec3d blast = crystal.getPos().add(0, 0.5, 0);
				if (!Placer.safeToDetonate(mc, blast)) {
					status = "holding (no totem)";
					if (++unsafeTicks > 70) {
						unsafeTicks = 0;
						fail(mc, "unsafe, backing off");
					}
					return;
				}
				unsafeTicks = 0;
				Placer.attack(mc, crystal);
				crystalsDone++;
				waitDeadline = Human.deadline(cfg.breakMin, cfg.breakMax);
				stage = Stage.BREAK_WAIT;
			}
			case BREAK_WAIT -> {
				if (Human.past(waitDeadline)) {
					// TH3BES: they popped a totem -> anchor on our obsidian
					if (kind == Kind.TH3BES && poppedTarget()) {
						stage = Stage.ANCHOR_FINISH;
						return;
					}
					if (crystalsDone < crystalTarget) {
						stage = Stage.CRYS_SELECT;
					} else if (blocksPlaced < blockTarget) {
						// BUTTERFLY second block goes next to the first one
						BlockPos second = Placer.adjacentSupported(mc, placePos);
						if (second == null) {
							finishOrRestore(mc);
							return;
						}
						placePos = second;
						against = null;
						stage = Stage.BLOCK_SELECT;
					} else {
						finishOrRestore(mc);
					}
				}
			}

			// ---- TH3BES: anchor on our obsidian after they pop ----
			case ANCHOR_FINISH -> {
				if (placePos == null) {
					startRestore(mc);
					return;
				}
				int slot = Placer.findHotbar(mc, Items.RESPAWN_ANCHOR);
				if (slot < 0) {
					startRestore(mc);
					return;
				}
				if (placer.ensureSelected(mc, slot)) {
					if (!aiming) {
						aim.lookAt(mc, faceCenter(placePos, Direction.UP));
						aiming = true;
						return;
					}
					if (aim.isActive()) return;
					boolean ok = Placer.placeBlock(mc, placePos, Direction.UP, faceCenter(placePos, Direction.UP));
					aiming = false;
					if (!ok) {
						startRestore(mc);
						return;
					}
					anchorCell = placePos.up(); // anchor sits on top of our obsidian
					status = "anchor down";
					// charge it, then the normal anchor detonate flow runs
					stage = Stage.AUX_SELECT;
				}
			}

			case RESTORE -> {
				boolean slotDone = origSlot < 0 || placer.ensureSelected(mc, origSlot);
				boolean aimDone = !aim.isActive();
				if (slotDone && aimDone) {
					stage = Stage.IDLE;
					status = "";
					origSlot = -1;
				}
			}
		}
	}

	// ------------------------------------------------------------- starting

	private void maybeStart(MinecraftClient mc) {
		if (mc.currentScreen != null) return;
		PlayerEntity t = TargetUtils.find(mc, HumanPvPClient.config.crystalRange);
		if (t == null) return;
		if (mc.player.getHealth() + mc.player.getAbsorptionAmount() < 4) return;

		long now = System.nanoTime();

		// attack triggered techniques (once per swing)
		if (CombatEvents.recentlyAttacked(450_000_000L)
				&& CombatEvents.lastAttackNanos != nextReadyAttack
				&& t.distanceTo(mc.player) < 4.6) {
			Kind k = null;
			if (HumanPvPClient.modules.isEnabled("butterfly")) k = Kind.BUTTERFLY;
			else if (HumanPvPClient.modules.isEnabled("dtap")) k = Kind.DTAP;
			else if (HumanPvPClient.modules.isEnabled("hitcrystaling")) k = Kind.HITCRYSTAL;

			if (k != null && ready(kindCooldown, k, now)) {
				nextReadyAttack = CombatEvents.lastAttackNanos; // one trigger per attack
				start(mc, k, t);
				return;
			}
		}

		// continuous techniques
		if (!Human.ready(nextReadyContinuous)) return;
		Kind k = null;
		if (HumanPvPClient.modules.isEnabled("th3bes")) k = Kind.TH3BES;
		else if (HumanPvPClient.modules.isEnabled("double_anchor")) k = Kind.DOUBLE_ANCHOR;
		else if (HumanPvPClient.modules.isEnabled("rainbow_anchor")) k = Kind.RAINBOW_ANCHOR;
		else if (HumanPvPClient.modules.isEnabled("ledging")
				&& t.getY() > mc.player.getY() + 1.5) k = Kind.LEDGING;
		else if (HumanPvPClient.modules.isEnabled("chainpopping")
				&& CombatEvents.chainWindowActive(t.getUuid())) k = Kind.CHAIN;
		else if (HumanPvPClient.modules.isEnabled("faceplacing")) k = Kind.FACEPLACE;

		if (k != null) start(mc, k, t);
	}

	private boolean ready(Map<Kind, Long> map, Kind k, long now) {
		Long r = map.get(k);
		return r == null || now >= r;
	}

	private void start(MinecraftClient mc, Kind k, PlayerEntity t) {
		kind = k;
		target = t;
		blocksPlaced = 0;
		crystalsDone = 0;
		retries = 0;
		placePos = null;
		anchorCell = null;
		against = null;
		crystal = null;
		aiming = false;
		unsafeTicks = 0;
		placeFails = 0;
		routineStart = System.nanoTime();
		savedYaw = mc.player.getYaw();
		savedPitch = mc.player.getPitch();
		origSlot = mc.player.getInventory().selectedSlot + 36;

		boolean fast = AdvancedModules.enabled("air_placing");
		switch (k) {
			case HITCRYSTAL -> { blockTarget = 1; crystalTarget = 1; }
			case DTAP -> { blockTarget = 1; crystalTarget = 2; }
			case BUTTERFLY -> { blockTarget = 2; crystalTarget = 2; }
			case FACEPLACE, LEDGING, CHAIN -> { blockTarget = 1; crystalTarget = 1; }
			case RAINBOW_ANCHOR -> { blockTarget = 1; crystalTarget = 0; }
			case DOUBLE_ANCHOR -> { blockTarget = 2; crystalTarget = 0; }
			case TH3BES -> { blockTarget = 1; crystalTarget = 3; } // up to 3 pops worth of facecrystal
		}

		int reactMin = cfg().reactionMin;
		int reactMax = cfg().reactionMax;
		if (fast) {
			reactMin = Math.max(20, reactMin / 2);
			reactMax = Math.max(40, reactMax / 2);
		}
		if (k == Kind.CHAIN) {
			reactMin = Math.max(20, reactMin / 2);
			reactMax = Math.max(40, reactMax / 2);
		}
		waitDeadline = Human.deadline(reactMin, reactMax);
		stage = Stage.START_WAIT;
		status = "reacting";
	}

	private Config cfg() {
		return HumanPvPClient.config;
	}

	// ------------------------------------------------------------- helpers

	private boolean usesAnchor() {
		return kind == Kind.RAINBOW_ANCHOR
				|| kind == Kind.DOUBLE_ANCHOR
				|| (kind == Kind.TH3BES && stage == Stage.ANCHOR_FINISH);
	}

	private Item blockItem(MinecraftClient mc) {
		return usesAnchor() ? Items.RESPAWN_ANCHOR : Items.OBSIDIAN;
	}

	private static String nameOf(Item i) {
		if (i == Items.OBSIDIAN) return "obsidian";
		if (i == Items.RESPAWN_ANCHOR) return "anchor";
		return "block";
	}

	private Pos strategy() {
		return switch (kind) {
			case FACEPLACE, TH3BES -> Pos.FACE;
			case LEDGING -> Pos.LEDGE;
			default -> Pos.UNDER;
		};
	}

	private BlockPos computePlacePos(MinecraftClient mc) {
		return switch (strategy()) {
			case UNDER -> Placer.supportUnder(mc, target);
			case FACE -> facePos(mc);
			case LEDGE -> ledgePos(mc);
		};
	}

	/** Upper hitbox first, else a supported cell beside them, else under them. */
	private BlockPos facePos(MinecraftClient mc) {
		BlockPos head = BlockPos.ofFloored(target.getX(), target.getY() + 1.35, target.getZ());
		if (mc.world.getBlockState(head).isAir()
				&& !new Box(head).intersects(TargetUtils.hitbox(target))) {
			BlockPos sup = head.down();
			if (Placer.isSolidSupport(mc.world.getBlockState(sup))) return head;
			// horizontal support for the head cell?
			BlockPos h = horizontalSupported(mc, head, true);
			if (h != null) return head;
		}
		BlockPos feet = BlockPos.ofFloored(target.getX(), target.getY() + 0.01, target.getZ());
		BlockPos beside = horizontalSupported(mc, feet, true);
		if (beside != null && !new Box(beside).intersects(TargetUtils.hitbox(target))) return beside;
		return Placer.supportUnder(mc, target);
	}

	/** Obsidian near the edge of the ledge, on our side. */
	private BlockPos ledgePos(MinecraftClient mc) {
		BlockPos feet = BlockPos.ofFloored(target.getX(), target.getY() + 0.01, target.getZ());
		BlockPos beside = horizontalSupported(mc, feet, true);
		if (beside != null && !new Box(beside).intersects(TargetUtils.hitbox(target))) return beside;
		return Placer.supportUnder(mc, target);
	}

	/** Supported air cell beside {@code base}, preferring the direction toward us. */
	private BlockPos horizontalSupported(MinecraftClient mc, BlockPos base, boolean towardMe) {
		Direction[] order = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
		if (towardMe && mc.player != null) {
			Direction me = dirBetween(base, mc.player.getBlockPos());
			if (me != null) {
				order = new Direction[]{me, opposite(me), order[0], order[1]};
			}
		}
		for (Direction d : order) {
			BlockPos p = base.offset(d);
			if (mc.world.getBlockState(p).isAir()
					&& Placer.isSolidSupport(mc.world.getBlockState(p.down()))) {
				return p;
			}
		}
		return null;
	}

	private void resolveAgainst(MinecraftClient mc) {
		against = null;
		face = null;
		if (placePos == null) return;
		BlockPos below = placePos.down();
		if (Placer.isSolidSupport(mc.world.getBlockState(below))) {
			against = below;
			face = Direction.UP;
			return;
		}
		Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
		for (Direction d : dirs) {
			BlockPos nb = placePos.offset(d.getOpposite());
			if (Placer.isSolidSupport(mc.world.getBlockState(nb))) {
				against = nb;
				face = d; // face of nb pointing at placePos
				return;
			}
		}
	}

	private static Direction dirBetween(BlockPos a, BlockPos b) {
		int dx = Integer.signum(b.getX() - a.getX());
		int dz = Integer.signum(b.getZ() - a.getZ());
		int dy = Integer.signum(b.getY() - a.getY());
		if (dy != 0) return dy > 0 ? Direction.UP : Direction.DOWN;
		if (dx == 0 && dz == 0) return null;
		if (dx != 0) return dx > 0 ? Direction.EAST : Direction.WEST;
		return dz > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	private static Direction opposite(Direction d) {
		return switch (d) {
			case NORTH -> Direction.SOUTH;
			case SOUTH -> Direction.NORTH;
			case EAST -> Direction.WEST;
			case WEST -> Direction.EAST;
			case UP -> Direction.DOWN;
			case DOWN -> Direction.UP;
		};
	}

	private static Vec3d faceCenter(BlockPos p, Direction f) {
		return new Vec3d(
				p.getX() + 0.5 + f.getOffsetX() * 0.5,
				p.getY() + 0.5 + f.getOffsetY() * 0.5,
				p.getZ() + 0.5 + f.getOffsetZ() * 0.5);
	}

	private EndCrystalEntity findCrystal(MinecraftClient mc, BlockPos on) {
		Box box = new Box(
				on.getX() - 1.5, on.getY() - 0.5, on.getZ() - 1.5,
				on.getX() + 2.5, on.getY() + 3.0, on.getZ() + 2.5);
		List<EndCrystalEntity> list = mc.world.getEntitiesByClass(EndCrystalEntity.class, box, e -> true);
		EndCrystalEntity best = null;
		double bd = Double.MAX_VALUE;
		Vec3d ref = new Vec3d(on.getX() + 0.5, on.getY() + 1.0, on.getZ() + 0.5);
		for (EndCrystalEntity e : list) {
			double d = e.getPos().distanceTo(ref);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		return best;
	}

	private int nonGlowstoneHotbar(MinecraftClient mc) {
		if (mc.player == null) return -1;
		int prefer = origSlot;
		if (prefer >= 36 && prefer <= 44) {
			if (!mc.player.playerScreenHandler.getSlot(prefer).getStack().isOf(Items.GLOWSTONE)) {
				return prefer;
			}
		}
		for (int i = 36; i <= 44; i++) {
			if (i == Placer.findHotbar(mc, Items.GLOWSTONE)) continue;
			if (i == Placer.findHotbar(mc, Items.RESPAWN_ANCHOR)) continue;
			if (i == Placer.findHotbar(mc, Items.END_CRYSTAL)) continue;
			if (!mc.player.playerScreenHandler.getSlot(i).getStack().isEmpty()) return i;
		}
		return -1;
	}

	private BlockPos shieldCell(MinecraftClient mc) {
		Direction me = dirBetween(anchorCell, mc.player.getBlockPos());
		if (me == null || me == Direction.UP || me == Direction.DOWN) {
			me = Direction.NORTH;
		}
		BlockPos cell = anchorCell.offset(me);
		if (!mc.world.getBlockState(cell).isAir()) return null;
		if (cell.equals(mc.player.getBlockPos()) || cell.equals(mc.player.getBlockPos().up())) return null;
		return cell;
	}

	private boolean poppedTarget() {
		// target actually popped a totem since we started this routine
		long pop = CombatEvents.popTime(target.getUuid());
		return pop != 0 && pop > routineStart;
	}

	private void next(MinecraftClient mc, Stage s) {
		stage = s;
	}

	private void fail(MinecraftClient mc, String why) {
		status = why;
		long now = System.nanoTime();
		nextReadyContinuous = now + Human.rand(500, 1300) * 1_000_000L;
		if (kind != null) {
			kindCooldown.put(kind, now + Human.rand(700, 1600) * 1_000_000L);
		}
		startRestore(mc);
	}

	private void finishOrRestore(MinecraftClient mc) {
		// set cooldown for this kind before restoring
		long now = System.nanoTime();
		boolean fast = AdvancedModules.enabled("air_placing");
		long cd;
		if (kind == Kind.CHAIN) {
			cd = Human.deadline(250, 650);
		} else if (usesAnchor()) {
			cd = Human.deadline(600 + cfg().placeMin, 1400 + cfg().placeMax);
		} else {
			cd = Human.deadline(450 + cfg().placeMin / 2, 1100 + cfg().placeMax);
		}
		if (fast) cd -= 150_000_000L;
		kindCooldown.put(kind, cd);
		nextReadyContinuous = cd;
		startRestore(mc);
	}

	private void startRestore(MinecraftClient mc) {
		stage = Stage.RESTORE;
		aiming = false;
		if (mc.player != null) {
			aim.restoreTo(savedYaw, savedPitch);
		}
	}
}
