package com.idcmcpvp.humanpvp.util;

import net.minecraft.world.entity.Entity;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Target selection: closest visible player in front-ish of us. */
public final class TargetUtils {
	private TargetUtils() {}

	public static Player find(Minecraft mc, double range) {
		if (mc.player == null || mc.level == null) return null;

		Player best = null;
		double bestScore = Double.MAX_VALUE;

		for (Player p : mc.level.players()) {
			if (p == mc.player) continue;
			if (p.isSpectator()) continue;
			if (!p.isAlive()) continue;

			double dist = p.distanceTo(mc.player);
			if (dist > range) continue;

			// line of sight: don't shoot through walls
			if (!mc.player.hasLineOfSight(p)) {
				continue;
			}

			// prefer players roughly in front of us, then nearest
			Vec3 diff = p.position().subtract(mc.player.position());
			double dot = diff.normalize().dot(viewDir(mc));
			double score = dist - dot * 2.5;
			if (score < bestScore) {
				bestScore = score;
				best = p;
			}
		}
		return best;
	}

	public static Vec3 viewDir(Minecraft mc) {
		float yaw = (float) Math.toRadians(mc.player.getYRot());
		float pitch = (float) Math.toRadians(mc.player.getXRot());
		double cp = Math.cos(pitch);
		return new Vec3(-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp);
	}

	/** Center of an entity's upper body - good aim point for crystaling. */
	public static Vec3 upperBody(Entity e) {
		return new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.75, e.getZ());
	}

	public static Vec3 center(Entity e) {
		return new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ());
	}

	/** Entity collision box. */
	public static AABB hitbox(Entity e) {
		return e.getBoundingBox();
	}

	public static AABB around(Vec3 v, double r) {
		return new AABB(v.x - r, v.y - r, v.z - r, v.x + r, v.y + r, v.z + r);
	}
}
