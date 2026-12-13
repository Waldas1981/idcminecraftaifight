package dev.arena.minecraftpvpai;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Reads only players the local client currently has in its rendered entity set. */
final class ClientPerception {
    private static final double MAX_TARGET_DISTANCE = 32.0D;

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
}
