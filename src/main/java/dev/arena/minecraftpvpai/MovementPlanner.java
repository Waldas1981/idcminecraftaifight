package dev.arena.minecraftpvpai;

import net.minecraft.world.entity.player.Player;

/** Tactical spacing and low-latency movement decisions for the melee profile. */
final class MovementPlanner {
    record Plan(boolean forward, boolean backward, boolean left, boolean right,
                boolean sprint, boolean jump, String action) {
        static Plan idle() {
            return new Plan(false, false, false, false, false, false, "Idle");
        }
    }

    private long nextJumpTick;

    Plan plan(Player self, double distance, OpponentModel opponentModel, long tick,
              boolean healing, boolean blocking, boolean hasMeleeWeapon) {
        double desiredDistance = PvpAiConfig.preferredDistance
                + (opponentModel.appearsAggressive() ? 0.25D : 0.0D);
        boolean criticalRetreat = self.getHealth() <= 6.0F;
        boolean retreat = healing || blocking || criticalRetreat;

        boolean forward = !retreat && distance > desiredDistance + 0.35D;
        boolean backward = retreat || distance < desiredDistance - 0.50D;
        if (forward && backward) forward = false;

        int strafeDirection = opponentModel.recommendedStrafe(tick);
        boolean obstacle = self.horizontalCollision;
        if (obstacle) strafeDirection = -strafeDirection;
        boolean left = PvpAiConfig.circleStrafe && strafeDirection < 0;
        boolean right = PvpAiConfig.circleStrafe && strafeDirection > 0;

        boolean jumpForSpacing = PvpAiConfig.jumpAssist && distance > 2.7D && distance < 5.3D;
        boolean jumpToRecover = obstacle;
        boolean jump = self.onGround() && tick >= this.nextJumpTick
                && (jumpForSpacing || jumpToRecover) && !healing;
        if (jump) this.nextJumpTick = tick + (jumpToRecover ? 16L : 24L);

        boolean sprint = PvpAiConfig.autoSprint && forward && !healing;
        String action;
        if (healing) {
            action = "Healing and retreating";
        } else if (blocking) {
            action = "Shielding and creating space";
        } else if (criticalRetreat) {
            action = "Low-health retreat";
        } else if (!hasMeleeWeapon) {
            action = "No sword/axe in hand";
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

    void reset() {
        this.nextJumpTick = 0L;
    }
}
