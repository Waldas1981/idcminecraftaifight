package com.idcmcpvp.humanpvp.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Target selection: closest visible player in front-ish of us. */
public final class TargetUtils {
	private TargetUtils() {}

	public static PlayerEntity find(MinecraftClient mc, double range) {
		if (mc.player == null || mc.world == null) return null;

		PlayerEntity best = null;
		double bestScore = Double.MAX_VALUE;

		for (PlayerEntity p : mc.world.getPlayers()) {
			if (p == mc.player) continue;
			if (p.isSpectator()) continue;
			if (!p.isAlive()) continue;

			double dist = p.distanceTo(mc.player);
			if (dist > range) continue;

			// line of sight: don't shoot through walls
			Vec3d eye = mc.player.getEyePos();
			Vec3d tp = p.getEyePos();
			if (mc.world.raycast(new net.minecraft.util.hit.RaycastContext(
					eye, tp, net.minecraft.util.hit.RaycastContext.ShapeType.VISUAL,
					net.minecraft.util.hit.RaycastContext.FluidHandling.NONE, mc.player)).getType()
					== net.minecraft.util.hit.HitResult.Type.BLOCK) {
				continue;
			}

			// prefer players roughly in front of us, then nearest
			Vec3d diff = p.getPos().subtract(mc.player.getPos());
			double dot = diff.normalize().dotProduct(viewDir(mc));
			double score = dist - dot * 2.5;
			if (score < bestScore) {
				bestScore = score;
				best = p;
			}
		}
		return best;
	}

	public static Vec3d viewDir(MinecraftClient mc) {
		float yaw = (float) Math.toRadians(mc.player.getYaw());
		float pitch = (float) Math.toRadians(mc.player.getPitch());
		double cp = Math.cos(pitch);
		return new Vec3d(-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp);
	}

	/** Center of an entity's upper body - good aim point for crystaling. */
	public static Vec3d upperBody(net.minecraft.entity.Entity e) {
		return new Vec3d(e.getX(), e.getY() + e.getHeight() * 0.75, e.getZ());
	}

	public static Vec3d center(net.minecraft.entity.Entity e) {
		return new Vec3d(e.getX(), e.getY() + e.getHeight() * 0.5, e.getZ());
	}

	/** Entity collision box (Entity has no getBoundingBox method in this mapping). */
	public static Box hitbox(net.minecraft.entity.Entity e) {
		return Box.of(center(e), e.getWidth(), e.getHeight(), e.getWidth());
	}

	public static Box around(Vec3d v, double r) {
		return new Box(v.x - r, v.y - r, v.z - r, v.x + r, v.y + r, v.z + r);
	}
}
