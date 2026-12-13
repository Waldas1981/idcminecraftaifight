package dev.arena.minecraftpvpai;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public final class MinecraftPvpAiClient implements ClientModInitializer {
    public static final String MOD_ID = "minecraft_pvp_ai";
    private static final PvpAiController CONTROLLER = new PvpAiController();
    // Minecraft 26.3 uses SDL3 scancodes; LEFTBRACKET is 47 and F8 is 65.
    private static final int LEFT_BRACKET_KEY = 47;
    private static final int F8_KEY = 65;
    private static KeyMapping settingsKey;
    private static KeyMapping emergencyStopKey;

    @Override
    public void onInitializeClient() {
        PvpAiConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "controls"));
        settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.minecraft_pvp_ai.open_settings",
                InputConstants.Type.KEYBOARD,
                LEFT_BRACKET_KEY,
                category));
        emergencyStopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.minecraft_pvp_ai.emergency_stop",
                InputConstants.Type.KEYBOARD,
                F8_KEY,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(MinecraftPvpAiClient::onClientTick);
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(MOD_ID, "status"),
                MinecraftPvpAiClient::renderStatus);
    }

    private static void onClientTick(Minecraft client) {
        while (emergencyStopKey.consumeClick()) {
            PvpAiConfig.enabled = false;
            PvpAiConfig.save();
        }
        while (settingsKey.consumeClick()) {
            if (client.gui.screen() instanceof PvpAiSettingsScreen settingsScreen) {
                settingsScreen.onClose();
            } else {
                client.gui.setScreen(new PvpAiSettingsScreen(client.gui.screen()));
            }
        }
        CONTROLLER.tick(client);
    }

    private static void renderStatus(GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker deltaTracker) {
        if (!PvpAiConfig.debugHud) return;

        Minecraft client = Minecraft.getInstance();
        String lineOne = "PvP AI  " + (CONTROLLER.isActive() ? "ENABLED" : "OFF") + "  |  " + CONTROLLER.statusLine();
        String lineTwo = CONTROLLER.detailLine();
        int width = Math.max(client.font.width(lineOne), client.font.width(lineTwo)) + 12;
        int height = client.font.lineHeight * 2 + 12;
        graphics.fill(7, 7, 7 + width, 7 + height, 0xC0141920);
        graphics.text(client.font, lineOne, 13, 12, 0xFFF2F5FA);
        graphics.text(client.font, lineTwo, 13, 12 + client.font.lineHeight, 0xFFBFC9D5);
    }
}
