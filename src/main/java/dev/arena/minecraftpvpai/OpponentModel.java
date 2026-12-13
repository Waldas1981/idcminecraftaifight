package dev.arena.minecraftpvpai;

import java.util.UUID;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A small online opponent model. It only uses positions the client is already allowed
 * to render; its counts are heuristics, not a trained or authoritative player model.
 */
final class OpponentModel {
    private UUID opponentId;
    private Vec3 previousPosition;
    private Vec3 previousSelfPosition;
    private int samples;
    private int approachingSamples;
    private int retreatingSamples;
    private int leftOrbitSamples;
    private int rightOrbitSamples;

    void reset() {
        this.opponentId = null;
        this.previousPosition = null;
        this.previousSelfPosition = null;
        this.samples = 0;
        this.approachingSamples = 0;
        this.retreatingSamples = 0;
        this.leftOrbitSamples = 0;
        this.rightOrbitSamples = 0;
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

        Vec3 movement = position.subtract(this.previousPosition);
        Vec3 toSelf = this.previousSelfPosition.subtract(this.previousPosition);
        if (movement.x * movement.x + movement.z * movement.z > 0.0004D) {
            double cross = movement.x * toSelf.z - movement.z * toSelf.x;
            if (cross > 0.01D) this.leftOrbitSamples++;
            if (cross < -0.01D) this.rightOrbitSamples++;

            // Use opponent movement relative to our last position, rather than total
            // range change, so our own pursuit is less likely to look like aggression.
            double closingMotion = movement.x * toSelf.x + movement.z * toSelf.z;
            if (closingMotion > 0.01D) this.approachingSamples++;
            if (closingMotion < -0.01D) this.retreatingSamples++;
            this.samples++;
        }

        this.previousPosition = position;
        this.previousSelfPosition = selfPosition;
    }

    /** True when the opponent has closed distance more often than they have opened it. */
    boolean appearsAggressive() {
        return this.samples >= 8 && this.approachingSamples > this.retreatingSamples * 1.25D;
    }

    /**
     * Returns the direction for our circle strafe. When a lateral tendency is observed,
     * the AI tries the opposite side; otherwise it periodically changes sides.
     */
    int recommendedStrafe(long tick) {
        if (this.leftOrbitSamples + this.rightOrbitSamples >= 6) {
            return this.leftOrbitSamples > this.rightOrbitSamples ? -1 : 1;
        }
        return ((tick / 32L) & 1L) == 0L ? 1 : -1;
    }

    String tendency() {
        if (this.appearsAggressive()) return "closing";
        if (this.samples >= 8 && this.retreatingSamples > this.approachingSamples * 1.25D) return "retreating";
        if (this.leftOrbitSamples + this.rightOrbitSamples >= 6) return "circling";
        return "unclassified";
    }
}
