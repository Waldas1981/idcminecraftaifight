package dev.arena.minecraftpvpai;

import java.util.UUID;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Low-confidence online tendencies from visible position changes and currently visible equipment. */
final class OpponentModel {
    private UUID opponentId;
    private Vec3 previousPosition;
    private Vec3 previousSelfPosition;
    private Vec3 previousDirection = Vec3.ZERO;
    private Vec3 horizontalVelocity = Vec3.ZERO;
    private int samples;
    private int approachingSamples;
    private int retreatingSamples;
    private int leftOrbitSamples;
    private int rightOrbitSamples;
    private int directionChanges;
    private int jumpingSamples;
    private int shieldUseSamples;
    private int rangedUseSamples;

    void reset() {
        this.opponentId = null;
        this.previousPosition = null;
        this.previousSelfPosition = null;
        this.previousDirection = Vec3.ZERO;
        this.horizontalVelocity = Vec3.ZERO;
        this.samples = 0;
        this.approachingSamples = 0;
        this.retreatingSamples = 0;
        this.leftOrbitSamples = 0;
        this.rightOrbitSamples = 0;
        this.directionChanges = 0;
        this.jumpingSamples = 0;
        this.shieldUseSamples = 0;
        this.rangedUseSamples = 0;
    }

    void observe(Player self, Player opponent) {
        UUID id = opponent.getUUID();
        Vec3 position = opponent.position();
        Vec3 selfPosition = self.position();
        if (!id.equals(this.opponentId)) {
            reset();
            this.opponentId = id;
            this.previousPosition = position;
            this.previousSelfPosition = selfPosition;
            return;
        }

        Vec3 movement = horizontal(position.subtract(this.previousPosition));
        Vec3 toSelf = horizontal(this.previousSelfPosition.subtract(this.previousPosition));
        double movementLengthSquared = movement.lengthSqr();
        if (movementLengthSquared > 0.0004D) {
            this.horizontalVelocity = movement;
            Vec3 direction = movement.normalize();
            if (this.previousDirection.lengthSqr() > 0.0001D
                    && direction.dot(this.previousDirection) < 0.45D) this.directionChanges++;
            this.previousDirection = direction;

            if (toSelf.lengthSqr() > 0.0001D) {
                double cross = movement.x * toSelf.z - movement.z * toSelf.x;
                if (cross > 0.01D) this.leftOrbitSamples++;
                if (cross < -0.01D) this.rightOrbitSamples++;

                // Use movement relative to our last position; this is still an estimate, not intent.
                double closingMotion = movement.x * toSelf.x + movement.z * toSelf.z;
                if (closingMotion > 0.01D) this.approachingSamples++;
                if (closingMotion < -0.01D) this.retreatingSamples++;
            }
            this.samples++;
        } else {
            this.horizontalVelocity = Vec3.ZERO;
        }

        if (!opponent.onGround() && opponent.getDeltaMovement().y > 0.03D) this.jumpingSamples++;
        if (opponent.isUsingItem() && opponent.getUseItem().is(Items.SHIELD)) this.shieldUseSamples++;
        if (opponent.isUsingItem() && (opponent.getUseItem().is(Items.BOW)
                || opponent.getUseItem().is(Items.CROSSBOW))) this.rangedUseSamples++;

        this.previousPosition = position;
        this.previousSelfPosition = selfPosition;
    }

    boolean appearsAggressive() {
        return this.samples >= 8 && this.approachingSamples > this.retreatingSamples * 1.25D;
    }

    int recommendedStrafe(long tick) {
        if (this.leftOrbitSamples + this.rightOrbitSamples >= 6) {
            return this.leftOrbitSamples > this.rightOrbitSamples ? -1 : 1;
        }
        // Change the side periodically so the baseline does not hold one fixed orbit forever.
        return ((tick / 32L) & 1L) == 0L ? 1 : -1;
    }

    Vec3 predictedAimPosition(Player target) {
        Vec3 lead = horizontal(this.horizontalVelocity).scale(1.5D);
        double length = Math.sqrt(lead.lengthSqr());
        if (length > 0.35D) lead = lead.scale(0.35D / length);
        return target.getEyePosition().add(lead);
    }

    String tendency() {
        if (this.rangedUseSamples >= 3) return "using a visible ranged weapon (estimate)";
        if (this.shieldUseSamples >= 3) return "blocking often (estimate)";
        if (this.jumpingSamples >= 5) return "jumping often (estimate)";
        if (this.appearsAggressive()) return "closing (estimate)";
        if (this.samples >= 8 && this.retreatingSamples > this.approachingSamples * 1.25D) return "retreating (estimate)";
        if (this.leftOrbitSamples + this.rightOrbitSamples >= 6) return "circling (estimate)";
        if (this.directionChanges >= 4) return "changing direction (estimate)";
        return "unclassified / uncertain";
    }

    private static Vec3 horizontal(Vec3 vector) {
        return new Vec3(vector.x, 0.0D, vector.z);
    }
}
