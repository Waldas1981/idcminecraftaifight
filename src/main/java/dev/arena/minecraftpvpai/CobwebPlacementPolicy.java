package dev.arena.minecraftpvpai;

/** Conservative gates for a single cobweb placement at a visible, grounded opponent. */
final class CobwebPlacementPolicy {
    static final double MIN_TARGET_DISTANCE = 1.25D;
    static final double MAX_TARGET_DISTANCE = 3.2D;
    static final long RETRY_TICKS = 20L;

    private CobwebPlacementPolicy() {
    }

    static boolean shouldAttempt(boolean enabled, boolean aboveRetreatHealthThreshold,
                                 int hotbarSlot, boolean targetVisible,
                                 boolean targetGrounded, boolean targetCellAir,
                                 boolean supportFaceSturdy, boolean placementFaceVisible,
                                 boolean targetCellDiffersFromPlayer, double targetDistance,
                                 long tick, long nextAttemptTick) {
        return enabled
                && aboveRetreatHealthThreshold
                && hotbarSlot >= 0 && hotbarSlot < 9
                && targetVisible
                && targetGrounded
                && targetCellAir
                && supportFaceSturdy
                && placementFaceVisible
                && targetCellDiffersFromPlayer
                && Double.isFinite(targetDistance)
                && targetDistance >= MIN_TARGET_DISTANCE
                && targetDistance <= MAX_TARGET_DISTANCE
                && tick >= nextAttemptTick;
    }
}
