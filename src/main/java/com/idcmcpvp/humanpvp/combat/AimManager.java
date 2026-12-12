package com.idcmcpvp.humanpvp.combat;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.config.Config;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Humanised camera control: turns towards a point over several ticks with
 * easing + random mouse jitter, and can slowly unwind back to a saved angle.
 */
public final class AimManager {
	private Vec3d point;
	private boolean restore;
	private float restoreYaw, restorePitch;
	private long doneAt;      // earliest tick count where we may finish
	private int ticks;
	private boolean active;
	private float smoothness;

	public boolean isActive() {
		return active;
	}

	/** Start looking at a world point over a randomised number of ticks. */
	public void lookAt(MinecraftClient mc, Vec3d target) {
		point = target;
		restore = false;
		ticks = 0;
		active = true;
		doneAt = Human.rand(HumanPvPClient.config.aimMin, HumanPvPClient.config.aimMax);
		smoothness = (float) Human.rand(0.34, 0.6);
	}

	/** Slowly turn back to a previously saved rotation. */
	public void restoreTo(float yaw, float pitch) {
		restore = true;
		restoreYaw = yaw;
		restorePitch = pitch;
		point = null;
		ticks = 0;
		active = true;
		doneAt = Human.rand(2, 4);
		smoothness = (float) Human.rand(0.25, 0.45);
	}

	public void cancel() {
		active = false;
		point = null;
		restore = false;
	}

	public void tick(MinecraftClient mc) {
		if (!active || mc.player == null) {
			active = false;
			return;
		}

		float curYaw = mc.player.getYaw();
		float curPitch = mc.player.getPitch();
		float desYaw = curYaw;
		float desPitch = curPitch;

		if (restore) {
			desYaw = restoreYaw;
			desPitch = restorePitch;
		} else if (point != null) {
			Vec3d eye = mc.player.getEyePos();
			double dx = point.x - eye.x;
			double dy = point.y - eye.y;
			double dz = point.z - eye.z;
			double horiz = Math.sqrt(dx * dx + dz * dz);
			desYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			desPitch = (float) Math.toDegrees(Math.atan2(-dy, horiz));
		}

		float dy = MathHelper.wrapDegrees(desYaw - curYaw);
		float dp = desPitch - curPitch;

		float jitterY = (float) Human.rand(-0.45, 0.45);
		float jitterP = (float) Human.rand(-0.35, 0.35);

		float stepY = MathHelper.clamp(dy * smoothness, -30f, 30f) + jitterY;
		float stepP = MathHelper.clamp(dp * smoothness, -26f, 26f) + jitterP;

		mc.player.setYaw(curYaw + stepY);
		mc.player.setPitch(MathHelper.clamp(curPitch + stepP, -90f, 90f));
		ticks++;

		boolean converged = Math.abs(MathHelper.wrapDegrees(desYaw - mc.player.getYaw())) < 2.2f
				&& Math.abs(desPitch - mc.player.getPitch()) < 2.2f;
		if (converged && ticks >= doneAt) {
			active = false;
			point = null;
			restore = false;
		}
		// safety: never spin forever
		if (ticks > 40) {
			active = false;
			point = null;
			restore = false;
		}
	}
}
