package com.idcmcpvp.humanpvp.combat;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.config.Config;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Humanised camera control: turns towards a point over several ticks with
 * easing + random mouse jitter, and can slowly unwind back to a saved angle.
 */
public final class AimManager {
	private Vec3 point;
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
	public void lookAt(Minecraft mc, Vec3 target) {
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

	public void tick(Minecraft mc) {
		if (!active || mc.player == null) {
			active = false;
			return;
		}

		float curYaw = mc.player.getYRot();
		float curPitch = mc.player.getXRot();
		float desYaw = curYaw;
		float desPitch = curPitch;

		if (restore) {
			desYaw = restoreYaw;
			desPitch = restorePitch;
		} else if (point != null) {
			Vec3 eye = mc.player.getEyePosition();
			double dx = point.x - eye.x;
			double dy = point.y - eye.y;
			double dz = point.z - eye.z;
			double horiz = Math.sqrt(dx * dx + dz * dz);
			desYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			desPitch = (float) Math.toDegrees(Math.atan2(-dy, horiz));
		}

		float dy = Mth.wrapDegrees(desYaw - curYaw);
		float dp = desPitch - curPitch;

		float jitterY = (float) Human.rand(-0.45, 0.45);
		float jitterP = (float) Human.rand(-0.35, 0.35);

		float stepY = Mth.clamp(dy * smoothness, -30f, 30f) + jitterY;
		float stepP = Mth.clamp(dp * smoothness, -26f, 26f) + jitterP;

		mc.player.setYRot(curYaw + stepY);
		mc.player.setXRot(Mth.clamp(curPitch + stepP, -90f, 90f));
		ticks++;

		boolean converged = Math.abs(Mth.wrapDegrees(desYaw - mc.player.getYRot())) < 2.2f
				&& Math.abs(desPitch - mc.player.getXRot()) < 2.2f;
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
