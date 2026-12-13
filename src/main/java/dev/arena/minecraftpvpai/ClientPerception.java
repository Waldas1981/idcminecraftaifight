package dev.arena.minecraftpvpai;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

/** Reads only players and dropped items the local client currently has in its rendered entity set. */
final class ClientPerception {
    private static final double MAX_TARGET_DISTANCE = 32.0D;
    private static final double MAX_PICKUP_APPROACH_DISTANCE = 14.0D;

    Player nearestOpponent(Minecraft client, Player self) {
        if (client.level == null) return null;
        Player closest = null;
        double closestDistance = MAX_TARGET_DISTANCE;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Player candidate) || candidate == self || !candidate.isAlive() || candidate.isSpectator()) {
                continue;
            }
            double distance = self.distanceTo(candidate);
            if (distance < closestDistance) {
                closest = candidate;
                closestDistance = distance;
            }
        }
        return closest;
    }

    boolean hasOtherRenderedPlayer(Minecraft client, Player self) {
        if (client.level == null) return false;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof Player candidate && candidate != self
                    && candidate.isAlive() && !candidate.isSpectator()) {
                return true;
            }
        }
        return false;
    }

    ItemEntity nearestUsefulDrop(Minecraft client, Player self, InventorySnapshot inventory) {
        if (client.level == null || inventory == null || !inventory.hasOpenMainSlot()) return null;
        ItemEntity closest = null;
        double closestDistance = MAX_PICKUP_APPROACH_DISTANCE;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || !item.isAlive()
                    || !self.hasLineOfSight(item)
                    || !InventorySnapshot.isUsefulPickup(item.getItem())) {
                continue;
            }
            double distance = self.distanceTo(item);
            if (distance < closestDistance) {
                closest = item;
                closestDistance = distance;
            }
        }
        return closest;
    }
}
