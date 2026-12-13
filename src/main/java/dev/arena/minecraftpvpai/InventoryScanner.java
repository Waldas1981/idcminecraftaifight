package dev.arena.minecraftpvpai;

import net.minecraft.world.entity.player.Player;

/** Refreshes a read-only snapshot of the local player's own inventory, never container contents. */
final class InventoryScanner {
    private static volatile InventorySnapshot latest;

    private InventoryScanner() {
    }

    static InventorySnapshot scan(Player player) {
        if (player == null) return latest;
        InventorySnapshot snapshot = InventorySnapshot.scan(player);
        latest = snapshot;
        PvpAiConfig.lastDetectedKit = snapshot.detectedKit();
        return snapshot;
    }

    static InventorySnapshot latest() {
        return latest;
    }

    static void clear() {
        latest = null;
        PvpAiConfig.lastDetectedKit = CombatKit.AUTO_DETECT;
    }
}
