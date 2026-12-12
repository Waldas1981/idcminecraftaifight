package com.idcmcpvp.humanpvp.mixin;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.event.CombatEvents;
import com.idcmcpvp.humanpvp.util.Human;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Humanises the two core PvP inputs:
 *  - left click  : randomised delay between swings (natural, jittery CPS)
 *  - right click : short reaction pause after a fresh press (no throttle
 *                  while an item is held, so bridging still works)
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {

	@Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
	private void humanpvp$gateAttack(CallbackInfoReturnable<Boolean> cir) {
		MinecraftClient self = (MinecraftClient) (Object) this;
		if (self.player == null || self.currentScreen != null) return;

		long now = System.nanoTime();
		if (now < HumanPvPClient.attackReadyAt) {
			cir.setReturnValue(false);
			return;
		}
		var cfg = HumanPvPClient.config;
		if (cfg != null) {
			HumanPvPClient.attackReadyAt = now
					+ Human.rand(cfg.attackMin, cfg.attackMax) * 1_000_000L;
		}
		CombatEvents.onAttackAttempt();
	}

	@Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
	private void humanpvp$gateUse(CallbackInfo ci) {
		MinecraftClient self = (MinecraftClient) (Object) this;
		if (self.player == null) return;
		long ready = HumanPvPClient.useReadyAt;
		if (ready != 0 && System.nanoTime() < ready) {
			ci.cancel();
		}
	}
}
