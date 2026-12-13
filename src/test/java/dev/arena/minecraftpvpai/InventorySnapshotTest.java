package dev.arena.minecraftpvpai;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class InventorySnapshotTest {
    @Test
    void cobwebRecommendationSignalRequiresAHotbarStack() {
        InventorySnapshot hotbarWeb = snapshot(List.of(new InventorySnapshot.SlotContent(
                8, "minecraft:cobweb", 16)));
        InventorySnapshot mainInventoryWeb = snapshot(List.of(new InventorySnapshot.SlotContent(
                9, "minecraft:cobweb", 16)));
        InventorySnapshot noWeb = snapshot(List.of());

        assertTrue(hotbarWeb.hasCobwebInHotbar());
        assertFalse(mainInventoryWeb.hasCobwebInHotbar());
        assertFalse(noWeb.hasCobwebInHotbar());
    }

    private static InventorySnapshot snapshot(List<InventorySnapshot.SlotContent> slotContents) {
        return new InventorySnapshot(CombatKit.FIST, 0, 36,
                0, 0, 0, 0, 0, 0, 0, -1,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false,
                slotContents);
    }
}
