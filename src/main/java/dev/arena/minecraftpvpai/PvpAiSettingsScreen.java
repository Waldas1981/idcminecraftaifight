package dev.arena.minecraftpvpai;

import java.util.Locale;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** In-game settings panel opened by the left bracket key. */
public final class PvpAiSettingsScreen extends Screen {
    private final Screen parent;

    public PvpAiSettingsScreen(Screen parent) {
        super(Component.literal("Minecraft PvP AI Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(660, Math.max(300, this.width - 24));
        int gap = 14;
        int columnWidth = (panelWidth - gap) / 2;
        int left = (this.width - panelWidth) / 2;
        int right = left + columnWidth + gap;
        int startY = 82;
        int stepY = 37;

        this.addSetting(left, startY, columnWidth, "Autonomous AI",
                () -> onOff(PvpAiConfig.enabled), () -> PvpAiConfig.enabled = !PvpAiConfig.enabled);
        this.addSetting(left, startY + stepY, columnWidth, "Difficulty",
                () -> titleCase(PvpAiConfig.difficulty.name()), () -> PvpAiConfig.difficulty = next(PvpAiConfig.difficulty));
        this.addSetting(left, startY + stepY * 2, columnWidth, "Decision reaction delay",
                () -> PvpAiConfig.reactionDelayMs == 0 ? "every client tick" : PvpAiConfig.reactionDelayMs + " ms",
                () -> PvpAiConfig.reactionDelayMs = nextValue(PvpAiConfig.reactionDelayMs, 0, 120, 240, 400));
        this.addSetting(left, startY + stepY * 3, columnWidth, "Preferred melee spacing",
                () -> String.format(Locale.ROOT, "%.1f blocks", PvpAiConfig.preferredDistance),
                () -> PvpAiConfig.preferredDistance = nextValue(PvpAiConfig.preferredDistance, 2.6D, 3.1D, 3.6D, 4.2D));
        this.addSetting(left, startY + stepY * 4, columnWidth, "Circle-strafe",
                () -> onOff(PvpAiConfig.circleStrafe), () -> PvpAiConfig.circleStrafe = !PvpAiConfig.circleStrafe);
        this.addSetting(left, startY + stepY * 5, columnWidth, "Jump assist",
                () -> onOff(PvpAiConfig.jumpAssist), () -> PvpAiConfig.jumpAssist = !PvpAiConfig.jumpAssist);

        this.addSetting(right, startY, columnWidth, "Auto sprint on pursuit",
                () -> onOff(PvpAiConfig.autoSprint), () -> PvpAiConfig.autoSprint = !PvpAiConfig.autoSprint);
        this.addSetting(right, startY + stepY, columnWidth, "Auto-select sword / axe",
                () -> onOff(PvpAiConfig.autoSelectWeapon), () -> PvpAiConfig.autoSelectWeapon = !PvpAiConfig.autoSelectWeapon);
        this.addSetting(right, startY + stepY * 2, columnWidth, "Auto-eat golden apples",
                () -> onOff(PvpAiConfig.autoHeal), () -> PvpAiConfig.autoHeal = !PvpAiConfig.autoHeal);
        this.addSetting(right, startY + stepY * 3, columnWidth, "Start healing at",
                () -> String.format(Locale.ROOT, "%.0f health", PvpAiConfig.healAtHealth),
                () -> PvpAiConfig.healAtHealth = nextValue(PvpAiConfig.healAtHealth, 6.0D, 8.0D, 10.0D, 12.0D));
        this.addSetting(right, startY + stepY * 4, columnWidth, "Auto-block with offhand shield",
                () -> onOff(PvpAiConfig.autoShield), () -> PvpAiConfig.autoShield = !PvpAiConfig.autoShield);
        this.addSetting(right, startY + stepY * 5, columnWidth, "Allow remote-server AI",
                () -> onOff(PvpAiConfig.allowRemoteAutomation), () -> PvpAiConfig.allowRemoteAutomation = !PvpAiConfig.allowRemoteAutomation);
        this.addSetting(right, startY + stepY * 6, columnWidth, "Debug HUD and decision logs",
                () -> onOff(PvpAiConfig.debugHud && PvpAiConfig.decisionLogging), () -> {
                    boolean enabled = !(PvpAiConfig.debugHud && PvpAiConfig.decisionLogging);
                    PvpAiConfig.debugHud = enabled;
                    PvpAiConfig.decisionLogging = enabled;
                });

        this.addRenderableWidget(Button.builder(Component.literal("Done"), button -> this.onClose())
                .pos(this.width / 2 - 60, this.height - 34)
                .size(120, 24)
                .build());
    }

    private void addSetting(int x, int y, int width, String label, Supplier<String> value, Runnable change) {
        Button button = Button.builder(settingMessage(label, value.get()), widget -> {
                    change.run();
                    PvpAiConfig.save();
                    widget.setMessage(settingMessage(label, value.get()));
                })
                .pos(x, y)
                .size(width, 28)
                .build();
        this.addRenderableWidget(button);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        this.extractBackground(graphics, mouseX, mouseY, delta);
        int panelWidth = Math.min(660, Math.max(300, this.width - 24));
        int panelLeft = (this.width - panelWidth) / 2;
        graphics.fill(panelLeft - 8, 15, panelLeft + panelWidth + 8, this.height - 12, 0xE610151C);
        graphics.centeredText(this.font, "Minecraft PvP AI", this.width / 2, 27, 0xFFF3F6FA);
        graphics.centeredText(this.font, "Client-side sword / axe practice controller  |  Hotkey: [",
                this.width / 2, 47, 0xFFBFC9D5);
        graphics.centeredText(this.font, "Only the first melee profile is implemented. Crystal, bow, potion and other styles are future work.",
                this.width / 2, 63, 0xFFFFD27A);
        graphics.text(this.font, "Remote-server automation is OFF by default; use it only where the server permits it.",
                panelLeft + 4, this.height - 59, 0xFFFFB0A0);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component settingMessage(String label, String value) {
        return Component.literal(label + ": " + value);
    }

    private static String onOff(boolean value) {
        return value ? "ON" : "OFF";
    }

    private static PvpAiConfig.Difficulty next(PvpAiConfig.Difficulty current) {
        PvpAiConfig.Difficulty[] values = PvpAiConfig.Difficulty.values();
        return values[(current.ordinal() + 1) % values.length];
    }

    private static String titleCase(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static int nextValue(int current, int... values) {
        for (int i = 0; i < values.length; i++) {
            if (current == values[i]) return values[(i + 1) % values.length];
        }
        return values[0];
    }

    private static double nextValue(double current, double... values) {
        for (int i = 0; i < values.length; i++) {
            if (Math.abs(current - values[i]) < 0.0001D) return values[(i + 1) % values.length];
        }
        return values[0];
    }
}
