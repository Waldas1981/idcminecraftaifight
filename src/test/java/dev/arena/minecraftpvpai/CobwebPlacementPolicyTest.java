package dev.arena.minecraftpvpai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CobwebPlacementPolicyTest {
    @Test
    void allowsOnlyAVisibleGroundedOpponentOnAPlaceableSupportedCell() {
        assertTrue(eligible(true, 2, true, true, true, true, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(false, 2, true, true, true, true, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, -1, true, true, true, true, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, 9, true, true, true, true, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, 2, false, true, true, true, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, 2, true, false, true, true, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, 2, true, true, false, true, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, 2, true, true, true, false, true, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, 2, true, true, true, true, false, true,
                2.0D, 20L, 20L));
        assertFalse(eligible(true, 2, true, true, true, true, true, false,
                2.0D, 20L, 20L));
    }

    @Test
    void doesNotSpendAWebBelowTheRetreatHealthThreshold() {
        assertFalse(CobwebPlacementPolicy.shouldAttempt(true, false, 2,
                true, true, true, true, true, true, 2.0D, 20L, 20L));
    }

    @Test
    void enforcesCloseRangeAndAttemptCooldown() {
        assertTrue(eligible(true, 0, true, true, true, true, true, true,
                CobwebPlacementPolicy.MIN_TARGET_DISTANCE, 20L, 20L));
        assertTrue(eligible(true, 0, true, true, true, true, true, true,
                CobwebPlacementPolicy.MAX_TARGET_DISTANCE, 20L, 20L));
        assertFalse(eligible(true, 0, true, true, true, true, true, true,
                CobwebPlacementPolicy.MIN_TARGET_DISTANCE - 0.01D, 20L, 20L));
        assertFalse(eligible(true, 0, true, true, true, true, true, true,
                CobwebPlacementPolicy.MAX_TARGET_DISTANCE + 0.01D, 20L, 20L));
        assertFalse(eligible(true, 0, true, true, true, true, true, true,
                Double.NaN, 20L, 20L));
        assertFalse(eligible(true, 0, true, true, true, true, true, true,
                2.0D, 19L, 20L));
        assertTrue(eligible(true, 0, true, true, true, true, true, true,
                2.0D, 20L, 20L));
    }

    private static boolean eligible(boolean enabled, int hotbarSlot, boolean targetVisible,
                                    boolean targetGrounded, boolean targetCellAir,
                                    boolean supportFaceSturdy, boolean placementFaceVisible,
                                    boolean targetCellDiffersFromPlayer, double targetDistance,
                                    long tick, long nextAttemptTick) {
        return CobwebPlacementPolicy.shouldAttempt(enabled, true, hotbarSlot, targetVisible,
                targetGrounded, targetCellAir, supportFaceSturdy, placementFaceVisible,
                targetCellDiffersFromPlayer, targetDistance, tick, nextAttemptTick);
    }
}
