package dev.arena.minecraftpvpai;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CombatKitTest {
    @Test
    void recognisesImplementedMeleeFamilies() {
        assertEquals(CombatKit.SWORD, CombatKit.detect(snapshot(1, 0, 0, 0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)));
        assertEquals(CombatKit.AXE_SHIELD, CombatKit.detect(snapshot(0, 1, 0, 0, 0, 1, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)));
        assertTrue(CombatKit.SWORD.hasDedicatedStrategy());
        assertTrue(CombatKit.AXE_SHIELD.hasDedicatedStrategy());
        assertFalse(CombatKit.CRYSTAL.hasDedicatedStrategy());
    }

    @Test
    void recognisesButDoesNotClaimSpecialistLoadoutSupport() {
        assertEquals(CombatKit.MACE, CombatKit.detect(snapshot(1, 1, 0, 0, 1, 1, 0, -1, 1, 1, 0, 0, 0, 0, 0, 0, 1, 1, 2)));
        assertEquals(CombatKit.CRYSTAL, CombatKit.detect(snapshot(1, 0, 0, 0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 0)));
        assertEquals(CombatKit.UHC, CombatKit.detect(snapshot(1, 1, 1, 0, 0, 1, 0, -1, 1, 0, 0, 1, 1, 1, 1, 0, 0, 0, 0)));
        assertEquals(CombatKit.POTION, CombatKit.detect(snapshot(1, 0, 0, 0, 0, 0, 0, -1, 0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0)));
        assertFalse(CombatKit.MACE.hasDedicatedStrategy());
        assertFalse(CombatKit.CRYSTAL.hasDedicatedStrategy());
        assertFalse(CombatKit.UHC.hasDedicatedStrategy());
    }

    @Test
    void resolvesMixedAndUnarmedInventoriesConservatively() {
        assertEquals(CombatKit.SMP, CombatKit.detect(snapshot(1, 1, 0, 0, 0, 1, 1, 0, 4, 4, 0, 0, 0, 0, 0, 1, 0, 0, 0)));
        assertEquals(CombatKit.RANGED, CombatKit.detect(snapshot(0, 0, 1, 0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)));
        assertEquals(CombatKit.FIST, CombatKit.detect(snapshot(0, 0, 0, 0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)));
    }

    /** Field order: swords, axes, bows, crossbows, maces, shields, totems, hotbar totem slot,
     * food, golden apples, potions, blocks, webs, water buckets, lava buckets, pearls,
     * crystals, obsidian, wind charges. */
    private static InventorySnapshot snapshot(int swords, int axes, int bows, int crossbows,
                                              int maces, int shields, int totems, int totemHotbarSlot,
                                              int food, int apples, int potions, int blocks, int cobwebs,
                                              int water, int lava, int pearls, int crystals, int obsidian,
                                              int windCharges) {
        InventorySnapshot raw = new InventorySnapshot(CombatKit.FIST, 0, 10, swords, axes,
                bows, crossbows, maces, shields, totems, totemHotbarSlot, food, apples, potions,
                blocks, cobwebs, water, lava, pearls, crystals, obsidian, 0, windCharges,
                shields > 0, List.of());
        return new InventorySnapshot(CombatKit.detect(raw), raw.occupiedSlots(), raw.freeMainSlots(),
                raw.swordCount(), raw.axeCount(), raw.bowCount(), raw.crossbowCount(), raw.maceCount(),
                raw.shieldCount(), raw.totemCount(), raw.totemHotbarSlot(), raw.foodCount(),
                raw.goldenAppleCount(), raw.potionCount(), raw.blockStackCount(), raw.cobwebCount(),
                raw.waterBucketCount(), raw.lavaBucketCount(), raw.enderPearlCount(), raw.endCrystalCount(),
                raw.obsidianCount(), raw.respawnAnchorCount(), raw.windChargeCount(), raw.offhandShield(),
                raw.slotContents());
    }
}
