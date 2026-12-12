package com.idcmcpvp.humanpvp;

import com.idcmcpvp.humanpvp.combat.CrystalEngine;
import com.idcmcpvp.humanpvp.combat.InvRoutine;
import com.idcmcpvp.humanpvp.combat.AimManager;
import com.idcmcpvp.humanpvp.config.Config;
import com.idcmcpvp.humanpvp.config.ConfigManager;
import com.idcmcpvp.humanpvp.event.CombatEvents;
import com.idcmcpvp.humanpvp.gui.ClickGuiScreen;
import com.idcmcpvp.humanpvp.module.Module;
import com.idcmcpvp.humanpvp.module.ModuleManager;
import com.idcmcpvp.humanpvp.modules.UtilityModules;
import com.idcmcpvp.humanpvp.util.Human;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class HumanPvPClient implements ClientModInitializer {

	public static Config config;
	public static ModuleManager modules;

	// shared engines / services
	public static final CrystalEngine crystal = new CrystalEngine();
	public static final InvRoutine inv = new InvRoutine();
	public static final AimManager utilAim = new AimManager();

	// attack / use pacing fed by the mixin
	public static volatile long attackReadyAt = 0;
	public static volatile long useReadyAt = 0;

	public static KeyBinding guiKey;

	private static boolean prevUseKey;

	@Override
	public void onInitializeClient() {
		config = ConfigManager.load();
		modules = new ModuleManager();
		modules.registerAll();

		guiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.humanpvp.gui",
				GLFW.GLFW_KEY_RIGHT_BRACKET,
				"category.humanpvp"));

		ClientTickEvents.START_CLIENT_TICK.register(HumanPvPClient::startTick);
		ClientTickEvents.END_CLIENT_TICK.register(HumanPvPClient::endTick);

		HudRenderCallback.EVENT.register(HumanPvPClient::renderHud);

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ConfigManager.save(config));
	}

	private static void startTick(MinecraftClient mc) {
		if (mc.player == null) {
			prevUseKey = false;
			return;
		}

		// open the click GUI with ]
		while (guiKey.wasPressed()) {
			if (mc.currentScreen == null && mc.world != null) {
				mc.setScreen(new ClickGuiScreen());
			}
		}

		// human right-click reaction: a short random pause after each fresh press
		boolean pressed = mc.options.useKey.isPressed();
		if (pressed && !prevUseKey) {
			useReadyAt = System.nanoTime() + Human.rand(30, 110) * 1_000_000L;
		}
		prevUseKey = pressed;
	}

	private static void endTick(MinecraftClient mc) {
		if (mc.player == null || mc.world == null) {
			crystal.reset();
			inv.reset();
			utilAim.cancel();
			UtilityModules.warnings.clear();
			return;
		}

		CombatEvents.tick(mc);
		modules.tick(mc);
		inv.tick(mc);
		crystal.tick(mc);
		utilAim.tick(mc);
	}

	private static void renderHud(DrawContext ctx, RenderTickCounter counter) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.world == null) return;
		if (mc.currentScreen instanceof ClickGuiScreen) return;

		int x = 4;
		int y = 4;
		var tr = mc.textRenderer;

		ctx.drawTextWithShadow(tr, "HumanPvP", x, y, 0x66E0FF);
		y += 11;

		int shown = 0;
		for (Module m : modules.modules) {
			if (!m.enabled) continue;
			if (shown >= 14) {
				ctx.drawTextWithShadow(tr, "...", x, y, 0x888888);
				y += 9;
				break;
			}
			ctx.drawTextWithShadow(tr, "• " + m.name, x, y, 0xB0FF9B);
			y += 9;
			shown++;
		}

		String cs = crystal.status();
		if (cs != null && !cs.isEmpty()) {
			ctx.drawTextWithShadow(tr, "Crystal: " + cs, x, y, 0xFFC46B);
			y += 9;
		}
		String is = inv.status();
		if (is != null && !is.isEmpty()) {
			ctx.drawTextWithShadow(tr, "Totem: " + is, x, y, 0xFFC46B);
			y += 9;
		}
		if (modules.isEnabled("gear_check")) {
			for (String w : UtilityModules.warnings) {
				ctx.drawTextWithShadow(tr, "⚠ " + w, x, y, 0xFF7B7B);
				y += 9;
			}
		}

		// key hint, bottom left
		Text hint = Text.literal("] opens GUI");
		ctx.drawTextWithShadow(tr, hint, 4, mc.getWindow().getScaledHeight() - 12, 0x6E6E78);
	}
}
