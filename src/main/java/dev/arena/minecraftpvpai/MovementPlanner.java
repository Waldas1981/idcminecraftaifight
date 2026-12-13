package dev.arena.minecraftpvpai;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Tactical spacing, escape movement, and low-latency recovery decisions. */
final class MovementPlanner {
    record Plan(boolean forward, boolean backward, boolean left, boolean right,
                boolean sprint, boolean jump, String action) {
        static Plan idle() {
            return new Plan(false, false, false, false, false, false, "Idle");
        }
    }

    private long nextJumpTick;

    Plan plan(Player self, Player target, double distance, OpponentModel opponentModel, long tick,
              MeleeCombatController.Plan combatPlan, HazardAssessment hazard) {
        if (hazard.needsEscape()) {
            return this.escape(self, target, combatPlan, hazard);
        }

        if (target == null) return Plan.idle();

        double desiredDistance = PvpAiConfig.preferredDistance
                + (opponentModel.appearsAggressive() ? 0.25D : 0.0D);
        boolean criticalRetreat = self.getHealth() <= 6.0F;
        boolean retreat = combatPlan.healing() || combatPlan.eatingFood()
                || combatPlan.drinkingPotion() || combatPlan.blockingWithShield() || criticalRetreat;

        boolean forward = !retreat && distance > desiredDistance + 0.35D;
        boolean backward = retreat || distance < desiredDistance - 0.50D;
        if (forward && backward) forward = false;

        int strafeDirection = opponentModel.recommendedStrafe(tick);
        boolean obstacle = self.horizontalCollision;
        if (obstacle) strafeDirection = -strafeDirection;
        boolean left = PvpAiConfig.circleStrafe && strafeDirection < 0;
        boolean right = PvpAiConfig.circleStrafe && strafeDirection > 0;

        boolean jumpForSpacing = PvpAiConfig.jumpAssist && distance > 2.7D && distance < 5.3D
                && !combatPlan.consumingItem();
        boolean jumpToRecover = obstacle;
        boolean jump = self.onGround() && tick >= this.nextJumpTick
                && (jumpForSpacing || jumpToRecover) && !combatPlan.consumingItem();
        if (jump) this.nextJumpTick = tick + (jumpToRecover ? 16L : 24L);

        boolean sprint = PvpAiConfig.autoSprint && forward && !combatPlan.consumingItem();
        String action;
        if (combatPlan.healing()) {
            action = "Healing and retreating";
        } else if (combatPlan.eatingFood()) {
            action = "Eating food and creating space";
        } else if (combatPlan.drinkingPotion()) {
            action = "Drinking potion";
        } else if (combatPlan.blockingWithShield()) {
            action = "Shielding and creating space";
        } else if (criticalRetreat) {
            action = "Low-health retreat";
        } else if (!combatPlan.hasMeleeWeapon()) {
            action = "No sword/axe in inventory";
        } else if (distance > desiredDistance + 0.35D) {
            action = "Pursuing";
        } else if (distance < desiredDistance - 0.50D) {
            action = "Creating space";
        } else if (PvpAiConfig.circleStrafe) {
            action = "Strafing at preferred range";
        } else {
            action = "Holding preferred range";
        }
        if (obstacle) action += "; obstacle recovery";
        return new Plan(forward, backward, left, right, sprint, jump, action);
    }

    private Plan escape(Player self, Player target, MeleeCombatController.Plan combatPlan,
                       HazardAssessment hazard) {
        Vec3 escape = hazard.escapeDirection();
        if (escape.lengthSqr() < 0.0001D) {
            if (target != null) {
                escape = self.position().subtract(target.position());
                escape = new Vec3(escape.x, 0.0D, escape.z);
            }
            if (escape.lengthSqr() < 0.0001D) {
                double yaw = Math.toRadians(self.getYRot());
                escape = new Vec3(Math.sin(yaw), 0.0D, -Math.cos(yaw));
            }
        }
        escape = escape.normalize();

        double yaw = Math.toRadians(self.getYRot());
        Vec3 forwardAxis = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        Vec3 rightAxis = new Vec3(Math.cos(yaw), 0.0D, Math.sin(yaw));
        double forwardAmount = escape.dot(forwardAxis);
        double rightAmount = escape.dot(rightAxis);

        boolean forward = forwardAmount > 0.20D;
        boolean backward = forwardAmount < -0.20D;
        boolean right = rightAmount > 0.20D;
        boolean left = rightAmount < -0.20D;
        boolean jump = ((hazard.inCobweb() || hazard.inLava() || hazard.nearbyHeat()) && self.onGround())
                || self.horizontalCollision;
        boolean sprint = PvpAiConfig.autoSprint && !hazard.inLava() && !combatPlan.useItem();

        String action;
        if (combatPlan.placingWater()) {
            action = "Using water to escape " + hazard.description();
        } else if (combatPlan.drinkingPotion()) {
            action = "Using Fire Resistance and escaping " + hazard.description();
        } else if (combatPlan.breakingCobweb()) {
            action = "Breaking out of cobweb";
        } else {
            action = "Escaping " + hazard.description();
        }
        return new Plan(forward, backward, left, right, sprint, jump, action);
    }

    void reset() {
        this.nextJumpTick = 0L;
    }
}
