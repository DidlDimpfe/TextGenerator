package de.philw.textgenerator.manager;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.ui.value.Block;
import de.philw.textgenerator.utils.FileUtil;
import de.philw.textgenerator.utils.Validator;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Per-player default settings stored in playerSettings.yml, falling back to server defaults in config.yml.
 * Prevents players on multiplayer servers from overwriting each other's settings.
 */
public final class PlayerSettingsManager {

    private static final Object SAVE_LOCK = new Object();
    private static File file;
    private static YamlConfiguration data;

    private PlayerSettingsManager() {
    }

    public static void setUpManager() {
        TextGenerator plugin = TextGenerator.getInstance();
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        file = new File(plugin.getDataFolder(), "playerSettings.yml");
        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create playerSettings.yml", e);
            }
        }
        data = YamlConfiguration.loadConfiguration(file);
    }

    public static Block getBlock(UUID uuid) {
        String raw = data.getString(uuid + ".block");
        Block block = Block.fromName(raw);
        return block != null ? block : ConfigManager.getBlock();
    }

    public static void setBlock(UUID uuid, Block block) {
        data.set(uuid + ".block", block.name());
        saveAsync();
    }

    public static String getFontName(UUID uuid) {
        String raw = data.getString(uuid + ".fontName");
        if (raw != null && Validator.isValidFont(raw)) {
            return FontManager.resolveRenderableFontName(raw);
        }
        return ConfigManager.getFontName();
    }

    public static void setFontName(UUID uuid, String fontName) {
        data.set(uuid + ".fontName", fontName);
        saveAsync();
    }

    public static int getFontSize(UUID uuid) {
        String raw = data.getString(uuid + ".fontSize");
        if (raw != null && Validator.isValidFontSize(raw)) {
            return Integer.parseInt(raw);
        }
        return ConfigManager.getFontSize();
    }

    public static void setFontSize(UUID uuid, int fontSize) {
        data.set(uuid + ".fontSize", fontSize);
        saveAsync();
    }

    public static int getFontStyle(UUID uuid) {
        String raw = data.getString(uuid + ".fontStyle");
        if (raw != null && Validator.isValidFontStyle(raw)) {
            return FileUtil.fromFontStyleStringToInt(raw);
        }
        return ConfigManager.getFontStyle();
    }

    public static void setFontStyle(UUID uuid, String fontStyle) {
        data.set(uuid + ".fontStyle", fontStyle);
        saveAsync();
    }

    public static boolean isUnderline(UUID uuid) {
        if (data.isSet(uuid + ".underline")) {
            return data.getBoolean(uuid + ".underline");
        }
        return ConfigManager.isUnderline();
    }

    public static void setUnderline(UUID uuid, boolean underline) {
        data.set(uuid + ".underline", underline);
        saveAsync();
    }

    public static int getLineSpacing(UUID uuid) {
        String raw = data.getString(uuid + ".lineSpacing");
        if (raw != null && Validator.isValidLineSpacing(raw)) {
            return Integer.parseInt(raw);
        }
        return ConfigManager.getLineSpacing();
    }

    public static void setLineSpacing(UUID uuid, int lineSpacing) {
        data.set(uuid + ".lineSpacing", lineSpacing);
        saveAsync();
    }

    public static int getPlacementRange(UUID uuid) {
        String raw = data.getString(uuid + ".placementRange");
        if (raw != null && Validator.isValidPlacementRange(raw)) {
            return Integer.parseInt(raw);
        }
        return ConfigManager.getPlacementRange();
    }

    public static void setPlacementRange(UUID uuid, int placementRange) {
        data.set(uuid + ".placementRange", placementRange);
        saveAsync();
    }

    public static boolean isDragToMove(UUID uuid) {
        if (data.isSet(uuid + ".dragToMove")) {
            return data.getBoolean(uuid + ".dragToMove");
        }
        return ConfigManager.isDragToMove();
    }

    public static void setDragToMove(UUID uuid, boolean dragToMove) {
        data.set(uuid + ".dragToMove", dragToMove);
        saveAsync();
    }

    public static void saveAsync() {
        String snapshot = data.saveToString();
        TextGenerator plugin = TextGenerator.getInstance();
        if (!plugin.isEnabled()) {
            writeSnapshot(snapshot);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> writeSnapshot(snapshot));
    }

    public static void saveSync() {
        if (data != null && file != null) {
            writeSnapshot(data.saveToString());
        }
    }

    private static void writeSnapshot(String yamlContent) {
        synchronized (SAVE_LOCK) {
            try {
                Files.writeString(file.toPath(), yamlContent, StandardCharsets.UTF_8);
            } catch (IOException e) {
                TextGenerator.getInstance().getLogger().log(Level.SEVERE, "Could not save playerSettings.yml", e);
            }
        }
    }
}
