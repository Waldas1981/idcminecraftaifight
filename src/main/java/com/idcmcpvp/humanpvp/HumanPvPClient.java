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
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.DeltaTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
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

	public static KeyMapping guiKey;

	private static boolean prevUseKey;

	@Override
	public void onInitializeClient() {
		config = ConfigManager.load();
		modules = new ModuleManager();
		modules.registerAll();

		guiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.humanpvp.gui",
				InputConstants.Type.KEYBOARD,
				GLFW.GLFW_KEY_RIGHT_BRACKET,
				KeyMapping.Category.MISC));

		ClientTickEvents.START_CLIENT_TICK.register(HumanPvPClient::startTick);
		ClientTickEvents.END_CLIENT_TICK.register(HumanPvPClient::endTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("humanpvp", "hud"), HumanPvPClient::renderHud);

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ConfigManager.save(config));
	}

	private static void startTick(Minecraft mc) {
		if (mc.player == null) {
			prevUseKey = false;
			return;
		}

		// open the click GUI with ]
		while (guiKey.consumeClick()) {
			if (mc.gui.screen() == null && mc.level != null) {
				mc.gui.setScreen(new ClickGuiScreen());
			}
		}

		// human right-click reaction: a short random pause after each fresh press
		boolean pressed = mc.options.keyUse.isDown();
		if (pressed && !prevUseKey) {
			useReadyAt = System.nanoTime() + Human.rand(30, 110) * 1_000_000L;
		}
		prevUseKey = pressed;
	}

	private static void endTick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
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

	private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker counter) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		if (mc.gui.screen() instanceof ClickGuiScreen) return;

		int x = 4;
		int y = 4;
		var tr = mc.font;

		ctx.text(tr, "HumanPvP", x, y, 0x66E0FF);
		y += 11;

		int shown = 0;
		for (Module m : modules.modules) {
			if (!m.enabled) continue;
			if (shown >= 14) {
				ctx.text(tr, "...", x, y, 0x888888);
				y += 9;
				break;
			}
			ctx.text(tr, "• " + m.name, x, y, 0xB0FF9B);
			y += 9;
			shown++;
		}

		String cs = crystal.status();
		if (cs != null && !cs.isEmpty()) {
			ctx.text(tr, "Crystal: " + cs, x, y, 0xFFC46B);
			y += 9;
		}
		String is = inv.status();
		if (is != null && !is.isEmpty()) {
			ctx.text(tr, "Totem: " + is, x, y, 0xFFC46B);
			y += 9;
		}
		if (modules.isEnabled("gear_check")) {
			for (String w : UtilityModules.warnings) {
				ctx.text(tr, "⚠ " + w, x, y, 0xFF7B7B);
				y += 9;
			}
		}

		// key hint, bottom left
		Component hint = Component.literal("] opens GUI");
		ctx.text(tr, hint, 4, ctx.guiHeight() - 12, 0x6E6E78);
	}
}
