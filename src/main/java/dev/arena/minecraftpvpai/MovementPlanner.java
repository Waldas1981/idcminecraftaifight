package dev.arena.minecraftpvpai;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Short-horizon spacing, pursuit, strafing, recovery, and local route-safety decisions. */
final class MovementPlanner {
    record Plan(boolean forward, boolean backward, boolean left, boolean right,
                boolean sprint, boolean jump, String action) {
        static Plan idle() {
            return new Plan(false, false, false, false, false, false, "Idle");
        }
    }

    private long nextJumpTick;
    private long sprintResetUntilTick;

    Plan plan(ClientLevel level, Player self, Player target, double distance, OpponentModel opponentModel,
              long tick, MeleeCombatController.Plan combatPlan, HazardAssessment hazard) {
        if (hazard.needsEscape()) return this.escape(level, self, target, combatPlan, hazard);
        if (target == null) return Plan.idle();

        double desiredDistance = PvpAiConfig.preferredDistance
                + (opponentModel.appearsAggressive() ? 0.25D : 0.0D);
        boolean criticalRetreat = self.getHealth() <= 6.0F;
        boolean retreat = combatPlan.consumingItem() || combatPlan.blockingWithShield() || criticalRetreat;
        boolean unarmed = !combatPlan.hasMeleeWeapon() && !combatPlan.consumingItem()
                && !combatPlan.placingCobweb();

        boolean forward = !retreat && !unarmed && distance > desiredDistance + 0.35D;
        boolean backward = retreat || unarmed || distance < desiredDistance - 0.50D;
        if (forward && backward) forward = false;

        int strafeDirection = opponentModel.recommendedStrafe(tick);
        boolean obstacle = self.horizontalCollision;
        if (obstacle) strafeDirection = -strafeDirection;
        boolean left = PvpAiConfig.circleStrafe && strafeDirection < 0;
        boolean right = PvpAiConfig.circleStrafe && strafeDirection > 0;

        boolean jumpForSpacing = PvpAiConfig.jumpAssist && distance > 2.7D && distance < 5.3D
                && !combatPlan.consumingItem() && !retreat;
        boolean jumpToRecover = obstacle;
        boolean jump = self.onGround() && tick >= this.nextJumpTick
                && (jumpForSpacing || jumpToRecover) && !combatPlan.consumingItem();
        if (jump) this.nextJumpTick = tick + (jumpToRecover ? 16L : 24L);

        boolean sprint = PvpAiConfig.autoSprint && forward && !combatPlan.consumingItem()
                && self.getFoodData().getFoodLevel() > 6;
        if (PvpAiConfig.sprintReset && tick < this.sprintResetUntilTick) {
            forward = false;
            sprint = false;
        }

        Plan proposed = new Plan(forward, backward, left, right, sprint, jump, "");
        Plan safe = this.keepOnSafeRoute(level, self, proposed, strafeDirection);
        String action;
        if (combatPlan.action().startsWith("Equipping totem")) {
            action = combatPlan.action();
        } else if (combatPlan.placingCobweb()) {
            action = "Setting up a visible cobweb placement";
        } else if (combatPlan.healing()) {
            action = "Healing only at a safer gap";
        } else if (combatPlan.eatingFood()) {
            action = "Eating food and creating space";
        } else if (combatPlan.drinkingPotion()) {
            action = "Drinking potion and creating space";
        } else if (combatPlan.blockingWithShield()) {
            action = "Shielding and creating space";
        } else if (criticalRetreat) {
            action = "Low-health retreat";
        } else if (unarmed) {
            action = "No melee weapon; keeping distance";
        } else if (!safe.equals(proposed)) {
            action = "Route blocked; choosing a safer angle";
        } else if (distance > desiredDistance + 0.35D) {
            action = "Pursuing at an angle";
        } else if (distance < desiredDistance - 0.50D) {
            action = "Creating space";
        } else if (PvpAiConfig.circleStrafe) {
            action = "Strafing at preferred range";
        } else {
            action = "Holding preferred range";
        }
        if (obstacle) action += "; obstacle recovery";
        return new Plan(safe.forward(), safe.backward(), safe.left(), safe.right(),
                safe.sprint(), safe.jump(), action);
    }

    Plan planToward(ClientLevel level, Player self, Vec3 destination, long tick) {
        Vec3 offset = horizontal(destination.subtract(self.position()));
        if (offset.lengthSqr() < 0.25D) return Plan.idle();
        Vec3 direction = offset.normalize();
        Plan proposed = this.keysForWorldDirection(self, direction, true, false, "Collecting nearby drop");
        Plan safe = this.keepOnSafeRoute(level, self, proposed, 1);
        if (safe.forward() || safe.backward() || safe.left() || safe.right()) {
            return new Plan(safe.forward(), safe.backward(), safe.left(), safe.right(),
                    PvpAiConfig.autoSprint && safe.forward() && self.getFoodData().getFoodLevel() > 6,
                    false, "Approaching a useful ground item");
        }
        return new Plan(false, false, false, false, false, self.onGround(), "Ground item route is blocked");
    }

    private Plan escape(ClientLevel level, Player self, Player target,
                        MeleeCombatController.Plan combatPlan, HazardAssessment hazard) {
        Vec3 ideal = horizontal(hazard.escapeDirection());
        if (ideal.lengthSqr() < 0.0001D && target != null) {
            ideal = horizontal(self.position().subtract(target.position()));
        }
        if (ideal.lengthSqr() < 0.0001D) {
            double yaw = Math.toRadians(self.getYRot());
            ideal = new Vec3(Math.sin(yaw), 0.0D, -Math.cos(yaw));
        }
        ideal = ideal.normalize();

        Vec3 selected = this.findSafeEscapeDirection(level, self, ideal);
        Plan route = this.keysForWorldDirection(self, selected, false, true, "");
        boolean jump = self.onGround() && (hazard.inCobweb() || hazard.inLava()
                || hazard.nearbyHeat() || self.horizontalCollision);
        boolean sprint = PvpAiConfig.autoSprint && !hazard.inLava() && !combatPlan.useItem()
                && self.getFoodData().getFoodLevel() > 6;

        String action;
        if (combatPlan.placingWater()) {
            action = "Using available water to escape " + hazard.description();
        } else if (combatPlan.drinkingPotion()) {
            action = "Using Fire Resistance and escaping " + hazard.description();
        } else if (combatPlan.breakingCobweb()) {
            action = "Breaking out of cobweb";
        } else if (hazard.projectileThreat()) {
            action = "Dodging a visible incoming arrow / trident";
        } else if (hazard.explosiveThreat()) {
            action = "Creating distance from a visible end crystal";
        } else {
            action = "Escaping " + hazard.description();
        }
        return new Plan(route.forward(), route.backward(), route.left(), route.right(), sprint, jump, action);
    }

    private Vec3 findSafeEscapeDirection(ClientLevel level, Player self, Vec3 ideal) {
        Vec3[] candidates = {
                ideal,
                rotate(ideal, Math.PI / 4.0D), rotate(ideal, -Math.PI / 4.0D),
                rotate(ideal, Math.PI / 2.0D), rotate(ideal, -Math.PI / 2.0D),
                ideal.scale(-1.0D)
        };
        for (Vec3 candidate : candidates) {
            Plan input = this.keysForWorldDirection(self, candidate, false, true, "");
            if (this.isSafeInput(level, self, input)) return candidate;
        }
        return ideal;
    }

    private Plan keepOnSafeRoute(ClientLevel level, Player self, Plan proposed, int preferredStrafe) {
        if (this.isSafeInput(level, self, proposed)) return proposed;

        Plan strafeOnly = new Plan(false, false, preferredStrafe < 0, preferredStrafe > 0,
                false, proposed.jump(), "");
        if (this.isSafeInput(level, self, strafeOnly)) return strafeOnly;

        Plan reverseStrafe = new Plan(false, false, preferredStrafe > 0, preferredStrafe < 0,
                false, proposed.jump(), "");
        if (this.isSafeInput(level, self, reverseStrafe)) return reverseStrafe;

        Plan forwardOnly = new Plan(proposed.forward(), false, false, false,
                proposed.sprint(), proposed.jump(), "");
        if (this.isSafeInput(level, self, forwardOnly)) return forwardOnly;

        Plan backOnly = new Plan(false, proposed.backward(), false, false, false, proposed.jump(), "");
        if (this.isSafeInput(level, self, backOnly)) return backOnly;

        return new Plan(false, false, false, false, false, proposed.jump(), "");
    }

    private boolean isSafeInput(ClientLevel level, Player self, Plan input) {
        Vec3 direction = this.worldDirection(self, input);
        if (direction.lengthSqr() < 0.0001D) return true;
        direction = direction.normalize();
        for (double distance : new double[]{0.45D, 0.85D}) {
            double x = self.getX() + direction.x * distance;
            double z = self.getZ() + direction.z * distance;
            BlockPos feet = BlockPos.containing(x, self.getY(), z);
            BlockState atFeet = level.getBlockState(feet);
            BlockState atHead = level.getBlockState(feet.above());
            BlockState support = level.getBlockState(feet.below());
            if (!isPassable(atFeet) || !isPassable(atHead) || support.isAir() || isHazard(support)) return false;
            if (isHazard(atFeet) || isHazard(atHead)) return false;
        }
        return true;
    }

    private Plan keysForWorldDirection(Player self, Vec3 direction, boolean sprint, boolean jump, String action) {
        double yaw = Math.toRadians(self.getYRot());
        Vec3 forwardAxis = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        Vec3 rightAxis = new Vec3(Math.cos(yaw), 0.0D, Math.sin(yaw));
        double forwardAmount = direction.dot(forwardAxis);
        double rightAmount = direction.dot(rightAxis);
        boolean forward = forwardAmount > 0.28D;
        boolean backward = forwardAmount < -0.28D;
        boolean right = rightAmount > 0.28D;
        boolean left = rightAmount < -0.28D;
        return new Plan(forward, backward, left, right, sprint && forward, jump, action);
    }

    private Vec3 worldDirection(Player self, Plan plan) {
        double yaw = Math.toRadians(self.getYRot());
        Vec3 forwardAxis = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        Vec3 rightAxis = new Vec3(Math.cos(yaw), 0.0D, Math.sin(yaw));
        double forward = (plan.forward() ? 1.0D : 0.0D) - (plan.backward() ? 1.0D : 0.0D);
        double sideways = (plan.right() ? 1.0D : 0.0D) - (plan.left() ? 1.0D : 0.0D);
        return forwardAxis.scale(forward).add(rightAxis.scale(sideways));
    }

    void noteAttackQueued(long tick) {
        if (PvpAiConfig.sprintReset) this.sprintResetUntilTick = tick + 2L;
    }

    boolean sprintResetActive(long tick) {
        return PvpAiConfig.sprintReset && tick < this.sprintResetUntilTick;
    }

    void reset() {
        this.nextJumpTick = 0L;
        this.sprintResetUntilTick = 0L;
    }

    private static boolean isPassable(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.COBWEB);
    }

    private static boolean isHazard(BlockState state) {
        return state.is(Blocks.LAVA) || state.is(Blocks.FIRE)
                || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.MAGMA_BLOCK);
    }

    private static Vec3 horizontal(Vec3 vector) {
        return new Vec3(vector.x, 0.0D, vector.z);
    }

    private static Vec3 rotate(Vec3 vector, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3(vector.x * cos - vector.z * sin, 0.0D,
                vector.x * sin + vector.z * cos);
    }
}
