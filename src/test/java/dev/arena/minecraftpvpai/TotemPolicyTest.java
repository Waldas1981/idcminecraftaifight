package dev.arena.minecraftpvpai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TotemPolicyTest {
    @Test
    void lowHealthThresholdIsInclusiveAndIndependentOfThreatPrediction() {
        assertTrue(TotemPolicy.shouldEquip(3.0D, true, true));
        assertTrue(TotemPolicy.shouldEquip(2.0D, true, true));
        assertFalse(TotemPolicy.shouldEquip(3.01D, true, true));
    }

    @Test
    void missingFoodAndShieldMustBothBeTrue() {
        assertTrue(TotemPolicy.shouldEquip(20.0D, false, false));
        assertFalse(TotemPolicy.shouldEquip(20.0D, true, false));
        assertFalse(TotemPolicy.shouldEquip(20.0D, false, true));
        assertFalse(TotemPolicy.shouldEquip(20.0D, true, true));
    }

    @Test
    void onlyCriticalHealthMayReplaceAnOffhandShield() {
        assertTrue(TotemPolicy.mayReplaceOffhandShield(3.0D));
        assertFalse(TotemPolicy.mayReplaceOffhandShield(3.01D));
    }
}
