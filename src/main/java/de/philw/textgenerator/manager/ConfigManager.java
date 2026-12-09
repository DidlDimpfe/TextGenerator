package de.philw.textgenerator.manager;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.ui.value.Block;
import de.philw.textgenerator.utils.FastBlockUpdate;
import de.philw.textgenerator.utils.FileUtil;
import de.philw.textgenerator.utils.Validator;
import org.bukkit.configuration.file.FileConfiguration;

import java.awt.Font;
import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

public final class ConfigManager {

    private static FileConfiguration config;

    private ConfigManager() {
    }

    public static void setUpConfig() {
        TextGenerator plugin = TextGenerator.getInstance();
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        config = plugin.getConfig();
        updateConfig();
    }

    public static Block getBlock() {
        String raw = config.getString("textSettings.block");
        Block block = Block.fromName(raw);
        if (block == null) {
            Block fallback = Block.getDefaultBlock();
            logInvalidValue(raw, fallback.name(), "block");
            return fallback;
        }
        return block;
    }

    public static void setBlock(Block block) {
        config.set("textSettings.block", block.name());
        saveConfig();
    }

    public static String getFontName() {
        String fontName = config.getString("textSettings.fontName");
        if (!Validator.isValidFont(fontName)) {
            String fallback = FontManager.getDefaultFontName();
            logInvalidValue(fontName, fallback, "font name");
            return fallback;
        }
        return FontManager.resolveDisplayFontName(fontName);
    }

    public static void setFontName(String fontName) {
        config.set("textSettings.fontName", fontName);
        saveConfig();
    }

    public static int getFontSize() {
        String size = config.getString("textSettings.fontSize");
        if (!Validator.isValidFontSize(size)) {
            int fallback = config.getDefaults() != null ? config.getDefaults().getInt("textSettings.fontSize", 15) : 15;
            logInvalidValue(size, String.valueOf(fallback), "font size");
            return fallback;
        }
        return Integer.parseInt(size);
    }

    public static void setFontSize(int size) {
        config.set("textSettings.fontSize", size);
        saveConfig();
    }

    public static int getFontStyle() {
        String fontStyle = config.getString("textSettings.fontStyle");
        if (!Validator.isValidFontStyle(fontStyle)) {
            String fallback = config.getDefaults() != null
                    ? config.getDefaults().getString("textSettings.fontStyle", "BOLD")
                    : "BOLD";
            logInvalidValue(fontStyle, fallback, "font style");
            return Font.BOLD;
        }
        return FileUtil.fromFontStyleStringToInt(fontStyle);
    }

    public static void setFontStyle(String fontStyle) {
        config.set("textSettings.fontStyle", fontStyle);
        saveConfig();
    }

    public static boolean isUnderline() {
        String bool = config.getString("textSettings.underline");
        if (Validator.isNoValidBoolean(bool)) {
            boolean fallback = config.getDefaults() != null && config.getDefaults().getBoolean("textSettings.underline", false);
            logInvalidValue(bool, String.valueOf(fallback), "underline");
            return fallback;
        }
        return Boolean.parseBoolean(bool.trim());
    }

    public static void setUnderline(boolean underline) {
        config.set("textSettings.underline", underline);
        saveConfig();
    }

    public static int getLineSpacing() {
        String spaceBetweenEachLine = config.getString("textSettings.lineSpacing");
        if (!Validator.isValidLineSpacing(spaceBetweenEachLine)) {
            int fallback = config.getDefaults() != null ? config.getDefaults().getInt("textSettings.lineSpacing", 2) : 2;
            logInvalidValue(spaceBetweenEachLine, String.valueOf(fallback), "lineSpacing");
            return fallback;
        }
        return Integer.parseInt(spaceBetweenEachLine);
    }

    public static void setLineSpacing(int lineSpacing) {
        config.set("textSettings.lineSpacing", lineSpacing);
        saveConfig();
    }

    public static int getPlacementRange() {
        String placementRange = config.getString("placementRange");
        if (!Validator.isValidPlacementRange(placementRange)) {
            int fallback = config.getDefaults() != null ? config.getDefaults().getInt("placementRange", 30) : 30;
            logInvalidValue(placementRange, String.valueOf(fallback), "placement range");
            return fallback;
        }
        return Integer.parseInt(placementRange);
    }

    public static void setPlacementRange(int placementRange) {
        config.set("placementRange", placementRange);
        saveConfig();
    }

    public static boolean isDragToMove() {
        String dragToMove = config.getString("dragToMove");
        if (Validator.isNoValidBoolean(dragToMove)) {
            boolean fallback = config.getDefaults() != null ? config.getDefaults().getBoolean("dragToMove", true) : true;
            logInvalidValue(dragToMove, String.valueOf(fallback), "drag to move");
            return fallback;
        }
        return Boolean.parseBoolean(dragToMove.trim());
    }

    public static void setDragToMove(boolean dragToMove) {
        config.set("dragToMove", dragToMove);
        saveConfig();
    }

    public static int getMaxBlocksPerTick() {
        int val = config.getInt("performance.maxBlocksPerTick", FastBlockUpdate.DEFAULT_MAX_BLOCKS_PER_TICK);
        return Math.max(100, Math.min(val, 50000));
    }

    public static long getMaxTickTimeNanos() {
        int ms = config.getInt("performance.maxTickTimeMs", 6);
        int clamped = Math.max(1, Math.min(ms, 25));
        return clamped * 1_000_000L;
    }

    public static boolean isHologramPreviewEnabled() {
        return config.getBoolean("preview.hologramEnabled", true);
    }

    public static int getMaxHologramEntities() {
        int val = config.getInt("preview.maxHologramEntities", 800);
        return Math.max(50, Math.min(val, 4000));
    }

    public static boolean isUpdateCheckerEnabled() {
        return config.getBoolean("updateChecker.enabled", true);
    }

    private static void logInvalidValue(String invalidValue, String defaultValue, String dataType) {
        TextGenerator.getInstance().getLogger().warning(
                "Invalid " + dataType + " '" + invalidValue + "' in config.yml. Falling back to '" + defaultValue + "'."
        );
    }

    public static void saveConfig() {
        try {
            config.save(new File(TextGenerator.getInstance().getDataFolder(), "config.yml"));
        } catch (IOException e) {
            TextGenerator.getInstance().getLogger().log(Level.SEVERE, "Could not save config.yml", e);
        }
    }

    private static void updateConfig() {
        if (config.getDefaults() == null) {
            return;
        }
        boolean changed = false;
        String[] keys = {
                "textSettings.block",
                "textSettings.fontName",
                "textSettings.fontSize",
                "textSettings.fontStyle",
                "textSettings.underline",
                "textSettings.lineSpacing",
                "placementRange",
                "dragToMove",
                "preview.hologramEnabled",
                "preview.maxHologramEntities",
                "updateChecker.enabled",
                "performance.maxBlocksPerTick",
                "performance.maxTickTimeMs"
        };
        for (String key : keys) {
            if (!config.isSet(key)) {
                config.set(key, config.getDefaults().get(key));
                changed = true;
            }
        }
        if (changed) {
            saveConfig();
        }
    }
}
