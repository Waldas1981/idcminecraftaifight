package dev.arena.minecraftpvpai;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Persistent client configuration. Values are deliberately conservative by default. */
public final class PvpAiConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraft_pvp_ai/config");
    private static final String FILE_NAME = "minecraft-pvp-ai.properties";

    public enum Difficulty {
        RELAXED(8.0F),
        STANDARD(17.0F),
        QUICK(30.0F);

        private final float maximumTurnDegreesPerTick;

        Difficulty(float maximumTurnDegreesPerTick) {
            this.maximumTurnDegreesPerTick = maximumTurnDegreesPerTick;
        }

        public float maximumTurnDegreesPerTick() {
            return this.maximumTurnDegreesPerTick;
        }
    }

    public static boolean enabled = false;
    public static Difficulty difficulty = Difficulty.STANDARD;
    public static int reactionDelayMs = 120;
    public static double preferredDistance = 3.1D;
    public static CombatKit kitOverride = CombatKit.AUTO_DETECT;
    public static boolean circleStrafe = true;
    public static boolean autoSprint = true;
    public static boolean jumpAssist = false;
    public static boolean sprintReset = false;
    public static boolean manualMovementPriority = true;
    public static boolean autoSelectWeapon = true;
    public static boolean autoHeal = true;
    public static double healAtHealth = 8.0D;
    public static boolean autoEatFood = true;
    public static int eatAtFoodLevel = 14;
    public static boolean autoUsePotions = true;
    public static boolean autoUseWaterBucket = true;
    public static boolean preferFallingHits = true;
    public static boolean autoShield = true;
    public static boolean autoEquipTotem = true;
    public static boolean autoPickupItems = true;
    public static boolean allowRemoteAutomation = false;
    public static boolean debugHud = true;
    public static boolean decisionLogging = true;
    public static CombatKit lastDetectedKit = CombatKit.AUTO_DETECT;

    private PvpAiConfig() {
    }

    public static void load() {
        Path path = configPath();
        if (!Files.exists(path)) {
            save();
            return;
        }

        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(path)) {
            properties.load(reader);
            enabled = readBoolean(properties, "enabled", false);
            difficulty = readEnum(properties, "difficulty", Difficulty.class, Difficulty.STANDARD);
            reactionDelayMs = clamp(readInt(properties, "reactionDelayMs", 120), 0, 1000);
            preferredDistance = clamp(readDouble(properties, "preferredDistance", 3.1D), 2.2D, 5.0D);
            kitOverride = readEnum(properties, "kitOverride", CombatKit.class, CombatKit.AUTO_DETECT);
            circleStrafe = readBoolean(properties, "circleStrafe", true);
            autoSprint = readBoolean(properties, "autoSprint", true);
            jumpAssist = readBoolean(properties, "jumpAssist", false);
            sprintReset = readBoolean(properties, "sprintReset", false);
            manualMovementPriority = readBoolean(properties, "manualMovementPriority", true);
            autoSelectWeapon = readBoolean(properties, "autoSelectWeapon", true);
            autoHeal = readBoolean(properties, "autoHeal", true);
            healAtHealth = clamp(readDouble(properties, "healAtHealth", 8.0D), 2.0D, 18.0D);
            autoEatFood = readBoolean(properties, "autoEatFood", true);
            eatAtFoodLevel = clamp(readInt(properties, "eatAtFoodLevel", 14), 6, 19);
            autoUsePotions = readBoolean(properties, "autoUsePotions", true);
            autoUseWaterBucket = readBoolean(properties, "autoUseWaterBucket", true);
            preferFallingHits = readBoolean(properties, "preferFallingHits", true);
            autoShield = readBoolean(properties, "autoShield", true);
            autoEquipTotem = readBoolean(properties, "autoEquipTotem", true);
            autoPickupItems = readBoolean(properties, "autoPickupItems", true);
            allowRemoteAutomation = readBoolean(properties, "allowRemoteAutomation", false);
            debugHud = readBoolean(properties, "debugHud", true);
            decisionLogging = readBoolean(properties, "decisionLogging", true);
            LOGGER.info("Loaded PvP AI settings from {}", path);
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.error("Could not read PvP AI settings from {}; defaults will be used", path, exception);
            save();
        }
    }

    public static void save() {
        Path path = configPath();
        Properties properties = new Properties();
        properties.setProperty("enabled", Boolean.toString(enabled));
        properties.setProperty("difficulty", difficulty.name());
        properties.setProperty("reactionDelayMs", Integer.toString(reactionDelayMs));
        properties.setProperty("preferredDistance", Double.toString(preferredDistance));
        properties.setProperty("kitOverride", kitOverride.name());
        properties.setProperty("circleStrafe", Boolean.toString(circleStrafe));
        properties.setProperty("autoSprint", Boolean.toString(autoSprint));
        properties.setProperty("jumpAssist", Boolean.toString(jumpAssist));
        properties.setProperty("sprintReset", Boolean.toString(sprintReset));
        properties.setProperty("manualMovementPriority", Boolean.toString(manualMovementPriority));
        properties.setProperty("autoSelectWeapon", Boolean.toString(autoSelectWeapon));
        properties.setProperty("autoHeal", Boolean.toString(autoHeal));
        properties.setProperty("healAtHealth", Double.toString(healAtHealth));
        properties.setProperty("autoEatFood", Boolean.toString(autoEatFood));
        properties.setProperty("eatAtFoodLevel", Integer.toString(eatAtFoodLevel));
        properties.setProperty("autoUsePotions", Boolean.toString(autoUsePotions));
        properties.setProperty("autoUseWaterBucket", Boolean.toString(autoUseWaterBucket));
        properties.setProperty("preferFallingHits", Boolean.toString(preferFallingHits));
        properties.setProperty("autoShield", Boolean.toString(autoShield));
        properties.setProperty("autoEquipTotem", Boolean.toString(autoEquipTotem));
        properties.setProperty("autoPickupItems", Boolean.toString(autoPickupItems));
        properties.setProperty("allowRemoteAutomation", Boolean.toString(allowRemoteAutomation));
        properties.setProperty("debugHud", Boolean.toString(debugHud));
        properties.setProperty("decisionLogging", Boolean.toString(decisionLogging));

        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                properties.store(writer, "Minecraft PvP AI client settings");
            }
        } catch (IOException exception) {
            LOGGER.error("Could not save PvP AI settings to {}", path, exception);
        }
    }

    public static CombatKit activeKit(InventorySnapshot inventory) {
        return kitOverride == CombatKit.AUTO_DETECT ? inventory.detectedKit() : kitOverride;
    }

    /** Applies conservative recommendations without silently enabling automation or remote play. */
    public static void applyRecommendedSettings(InventorySnapshot inventory) {
        CombatKit kit = inventory.detectedKit();
        kitOverride = CombatKit.AUTO_DETECT;
        difficulty = Difficulty.STANDARD;
        reactionDelayMs = 120;
        circleStrafe = true;
        autoSprint = true;
        jumpAssist = false;
        sprintReset = false;
        manualMovementPriority = true;
        autoSelectWeapon = true;
        autoHeal = true;
        autoEatFood = true;
        autoUsePotions = inventory.potionCount() > 0;
        autoUseWaterBucket = inventory.waterBucketCount() > 0;
        preferFallingHits = true;
        autoShield = inventory.offhandShield();
        autoEquipTotem = true;
        autoPickupItems = true;

        preferredDistance = switch (kit) {
            case AXE_SHIELD, UHC, SMP -> 3.2D;
            case POTION -> 3.0D;
            case RANGED, CRYSTAL, MACE -> 3.4D;
            case SWORD, FIST, AUTO_DETECT -> 3.1D;
        };
        healAtHealth = kit == CombatKit.POTION || kit == CombatKit.UHC ? 9.0D : 8.0D;
        eatAtFoodLevel = 14;
        // Never override the user's separate server permission setting.
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    private static boolean readBoolean(Properties properties, String key, boolean fallback) {
        String value = properties.getProperty(key);
        if (value == null) return fallback;
        if (value.equalsIgnoreCase("true")) return true;
        if (value.equalsIgnoreCase("false")) return false;
        return fallback;
    }

    private static int readInt(Properties properties, String key, int fallback) {
        try {
            return Integer.parseInt(properties.getProperty(key, Integer.toString(fallback)).trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static double readDouble(Properties properties, String key, double fallback) {
        try {
            double value = Double.parseDouble(properties.getProperty(key, Double.toString(fallback)).trim());
            return Double.isFinite(value) ? value : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static <T extends Enum<T>> T readEnum(Properties properties, String key, Class<T> type, T fallback) {
        try {
            return Enum.valueOf(type, properties.getProperty(key, fallback.name()).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
