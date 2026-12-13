package dev.arena.minecraftpvpai;

import java.util.Locale;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Dark, compact dashboard and controls opened by the configurable left-bracket key. */
public final class PvpAiSettingsScreen extends Screen {
    private final Screen parent;

    public PvpAiSettingsScreen(Screen parent) {
        super(Component.literal("Minecraft PvP AI"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(780, Math.max(300, this.width - 24));
        int panelLeft = (this.width - panelWidth) / 2;
        int contentLeft = panelLeft + 12;
        int contentWidth = panelWidth - 24;
        int gap = 6;
        int actionWidth = Math.max(46, (contentWidth - gap * 3) / 4);
        int actionY = 76;
        int actionHeight = 22;

        Button startStop = Button.builder(Component.literal(PvpAiConfig.enabled ? "Stop AI" : "Start AI"), button -> {
                    PvpAiConfig.enabled = !PvpAiConfig.enabled;
                    PvpAiConfig.save();
                    button.setMessage(Component.literal(PvpAiConfig.enabled ? "Stop AI" : "Start AI"));
                })
                .pos(contentLeft, actionY).size(actionWidth, actionHeight).build();
        this.addRenderableWidget(startStop);

        Button emergencyStop = Button.builder(Component.literal("EMERGENCY STOP"), button -> {
                    PvpAiConfig.enabled = false;
                    PvpAiConfig.save();
                    startStop.setMessage(Component.literal("Start AI"));
                })
                .pos(contentLeft + (actionWidth + gap), actionY).size(actionWidth, actionHeight).build();
        this.addRenderableWidget(emergencyStop);

        this.addRenderableWidget(Button.builder(Component.literal("Scan kit"), button -> {
                    Minecraft client = Minecraft.getInstance();
                    InventorySnapshot snapshot = client.player == null ? null : InventoryScanner.scan(client.player);
                    button.setMessage(Component.literal(snapshot == null ? "Join a world first" : "Scanned: " + snapshot.detectedKit().label()));
                })
                .pos(contentLeft + (actionWidth + gap) * 2, actionY).size(actionWidth, actionHeight).build());

        this.addRenderableWidget(Button.builder(Component.literal("Auto recommend"), button -> {
                    Minecraft client = Minecraft.getInstance();
                    InventorySnapshot snapshot = client.player == null ? null : InventoryScanner.scan(client.player);
                    if (snapshot != null) {
                        PvpAiConfig.applyRecommendedSettings(snapshot);
                        PvpAiConfig.save();
                        button.setMessage(Component.literal("Recommended for " + snapshot.detectedKit().label()));
                    } else {
                        button.setMessage(Component.literal("Join a world first"));
                    }
                })
                .pos(contentLeft + (actionWidth + gap) * 3, actionY).size(actionWidth, actionHeight).build());

        this.addRenderableWidget(Button.builder(Component.literal(this.kitButtonLabel()), button -> {
                    CombatKit[] values = CombatKit.values();
                    PvpAiConfig.kitOverride = values[(PvpAiConfig.kitOverride.ordinal() + 1) % values.length];
                    PvpAiConfig.save();
                    button.setMessage(Component.literal(this.kitButtonLabel()));
                })
                .pos(contentLeft, actionY + 26).size(contentWidth, 20).build());

        int startY = Math.max(118, Math.min(129, this.height - 350));
        int rowStep = Math.min(23, Math.max(15, (this.height - startY - 77) / 12));
        int rowHeight = Math.max(14, Math.min(21, rowStep - 2));
        int columnWidth = (contentWidth - gap) / 2;
        int right = contentLeft + columnWidth + gap;

        this.addSetting(contentLeft, startY, columnWidth, rowHeight, "Difficulty",
                () -> titleCase(PvpAiConfig.difficulty.name()), () -> PvpAiConfig.difficulty = next(PvpAiConfig.difficulty));
        this.addSetting(contentLeft, startY + rowStep, columnWidth, rowHeight, "Reaction delay",
                () -> PvpAiConfig.reactionDelayMs + " ms", () -> PvpAiConfig.reactionDelayMs = nextValue(PvpAiConfig.reactionDelayMs, 0, 80, 120, 240, 400));
        this.addSetting(contentLeft, startY + rowStep * 2, columnWidth, rowHeight, "Preferred range",
                () -> String.format(Locale.ROOT, "%.1f blocks", PvpAiConfig.preferredDistance),
                () -> PvpAiConfig.preferredDistance = nextValue(PvpAiConfig.preferredDistance, 2.6D, 3.1D, 3.6D, 4.2D));
        this.addSetting(contentLeft, startY + rowStep * 3, columnWidth, rowHeight, "Circle-strafe",
                () -> onOff(PvpAiConfig.circleStrafe), () -> PvpAiConfig.circleStrafe = !PvpAiConfig.circleStrafe);
        this.addSetting(contentLeft, startY + rowStep * 4, columnWidth, rowHeight, "Sprint on approach",
                () -> onOff(PvpAiConfig.autoSprint), () -> PvpAiConfig.autoSprint = !PvpAiConfig.autoSprint);
        this.addSetting(contentLeft, startY + rowStep * 5, columnWidth, rowHeight, "Jump assist",
                () -> onOff(PvpAiConfig.jumpAssist), () -> PvpAiConfig.jumpAssist = !PvpAiConfig.jumpAssist);
        this.addSetting(contentLeft, startY + rowStep * 6, columnWidth, rowHeight, "Optional W-tap sprint reset",
                () -> onOff(PvpAiConfig.sprintReset), () -> PvpAiConfig.sprintReset = !PvpAiConfig.sprintReset);
        this.addSetting(contentLeft, startY + rowStep * 7, columnWidth, rowHeight, "Auto-select sword / axe",
                () -> onOff(PvpAiConfig.autoSelectWeapon), () -> PvpAiConfig.autoSelectWeapon = !PvpAiConfig.autoSelectWeapon);
        this.addSetting(contentLeft, startY + rowStep * 8, columnWidth, rowHeight, "Time falling hits",
                () -> onOff(PvpAiConfig.preferFallingHits), () -> PvpAiConfig.preferFallingHits = !PvpAiConfig.preferFallingHits);
        this.addFixedSetting(contentLeft, startY + rowStep * 9, columnWidth, rowHeight,
                "Movement input", "ALWAYS WINS");
        this.addFixedSetting(contentLeft, startY + rowStep * 10, columnWidth, rowHeight,
                "Stop key", "F8");

        this.addSetting(right, startY, columnWidth, rowHeight, "Safe-gap healing",
                () -> onOff(PvpAiConfig.autoHeal), () -> PvpAiConfig.autoHeal = !PvpAiConfig.autoHeal);
        this.addSetting(right, startY + rowStep, columnWidth, rowHeight, "Heal at health",
                () -> String.format(Locale.ROOT, "%.0f", PvpAiConfig.healAtHealth),
                () -> PvpAiConfig.healAtHealth = nextValue(PvpAiConfig.healAtHealth, 6.0D, 8.0D, 10.0D, 12.0D));
        this.addSetting(right, startY + rowStep * 2, columnWidth, rowHeight, "Eat when hungry",
                () -> onOff(PvpAiConfig.autoEatFood), () -> PvpAiConfig.autoEatFood = !PvpAiConfig.autoEatFood);
        this.addSetting(right, startY + rowStep * 3, columnWidth, rowHeight, "Eat below food level",
                () -> Integer.toString(PvpAiConfig.eatAtFoodLevel), () -> PvpAiConfig.eatAtFoodLevel = nextValue(PvpAiConfig.eatAtFoodLevel, 8, 11, 14, 17));
        this.addSetting(right, startY + rowStep * 4, columnWidth, rowHeight, "Beneficial drinkable potions",
                () -> onOff(PvpAiConfig.autoUsePotions), () -> PvpAiConfig.autoUsePotions = !PvpAiConfig.autoUsePotions);
        this.addSetting(right, startY + rowStep * 5, columnWidth, rowHeight, "Water escape (where allowed)",
                () -> onOff(PvpAiConfig.autoUseWaterBucket), () -> PvpAiConfig.autoUseWaterBucket = !PvpAiConfig.autoUseWaterBucket);
        this.addSetting(right, startY + rowStep * 6, columnWidth, rowHeight, "Offhand shield response",
                () -> onOff(PvpAiConfig.autoShield), () -> PvpAiConfig.autoShield = !PvpAiConfig.autoShield);
        this.addSetting(right, startY + rowStep * 7, columnWidth, rowHeight, "Totem fallback (current code rule)",
                () -> onOff(PvpAiConfig.autoEquipTotem), () -> PvpAiConfig.autoEquipTotem = !PvpAiConfig.autoEquipTotem);
        this.addSetting(right, startY + rowStep * 8, columnWidth, rowHeight, "Place cobweb at visible opponent",
                () -> onOff(PvpAiConfig.autoPlaceCobwebs), () -> PvpAiConfig.autoPlaceCobwebs = !PvpAiConfig.autoPlaceCobwebs);
        this.addSetting(right, startY + rowStep * 9, columnWidth, rowHeight, "Approach useful drops when safe",
                () -> onOff(PvpAiConfig.autoPickupItems), () -> PvpAiConfig.autoPickupItems = !PvpAiConfig.autoPickupItems);
        this.addSetting(right, startY + rowStep * 10, columnWidth, rowHeight, "Allow remote-server AI",
                () -> onOff(PvpAiConfig.allowRemoteAutomation), () -> PvpAiConfig.allowRemoteAutomation = !PvpAiConfig.allowRemoteAutomation);
        this.addSetting(right, startY + rowStep * 11, columnWidth, rowHeight, "Debug HUD and decision logs",
                () -> onOff(PvpAiConfig.debugHud && PvpAiConfig.decisionLogging), () -> {
                    boolean enabled = !(PvpAiConfig.debugHud && PvpAiConfig.decisionLogging);
                    PvpAiConfig.debugHud = enabled;
                    PvpAiConfig.decisionLogging = enabled;
                });

        this.addRenderableWidget(Button.builder(Component.literal("Done"), button -> this.onClose())
                .pos(this.width / 2 - 55, this.height - 31).size(110, 22).build());
    }

    private void addSetting(int x, int y, int width, int height, String label,
                            Supplier<String> value, Runnable change) {
        Button button = Button.builder(settingMessage(label, value.get()), widget -> {
                    change.run();
                    PvpAiConfig.save();
                    widget.setMessage(settingMessage(label, value.get()));
                })
                .pos(x, y).size(width, height).build();
        this.addRenderableWidget(button);
    }

    private void addFixedSetting(int x, int y, int width, int height, String label, String value) {
        Button button = Button.builder(settingMessage(label, value), widget -> {})
                .pos(x, y).size(width, height).build();
        button.active = false;
        this.addRenderableWidget(button);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        this.extractBackground(graphics, mouseX, mouseY, delta);
        int panelWidth = Math.min(780, Math.max(300, this.width - 24));
        int panelLeft = (this.width - panelWidth) / 2;
        int panelRight = panelLeft + panelWidth;
        graphics.fill(panelLeft - 6, 13, panelRight + 6, this.height - 9, 0xF10C1118);
        graphics.fill(panelLeft - 6, 13, panelRight + 6, 15, 0xFF4CC9A7);
        graphics.fill(panelLeft + 8, 67, panelRight - 8, 68, 0xFF30414D);
        graphics.centeredText(this.font, "MINECRAFT PvP AI", this.width / 2, 22, 0xFFF4F7FA);

        Minecraft client = Minecraft.getInstance();
        String connection = client.player == null ? "No world" : (client.isLocalServer() ? "Local world" : "Remote server");
        String state = PvpAiConfig.enabled ? "AI ON" : "AI OFF";
        graphics.centeredText(this.font, state + "  |  " + connection + "  |  manual movement ALWAYS wins",
                this.width / 2, 39, PvpAiConfig.enabled ? 0xFF72E6BD : 0xFFB9C5D0);

        InventorySnapshot snapshot = InventoryScanner.latest();
        String kit = snapshot == null ? "Kit scan: join a world" : "Kit scan: " + snapshot.summary();
        graphics.centeredText(this.font, kit, this.width / 2, 54, 0xFFB9C5D0);
        graphics.centeredText(this.font, "Movement keys always override AI steering. Press F8 for an emergency stop.",
                this.width / 2, this.height - 49, 0xFFFFD27A);
        graphics.centeredText(this.font, "Use only in worlds/servers that permit client automation.",
                this.width / 2, this.height - 38, 0xFFCF9F91);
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

    private String kitButtonLabel() {
        String detected = PvpAiConfig.lastDetectedKit == null ? "Scan first" : PvpAiConfig.lastDetectedKit.label();
        return "Kit override: " + PvpAiConfig.kitOverride.label() + " | detected: " + detected + " (click to cycle)";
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
