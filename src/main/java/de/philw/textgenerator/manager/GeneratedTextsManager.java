package de.philw.textgenerator.manager;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.ui.value.Block;
import de.philw.textgenerator.utils.Cuboid;
import de.philw.textgenerator.utils.Direction;
import de.philw.textgenerator.utils.FileUtil;
import de.philw.textgenerator.utils.TextInstance;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

public final class GeneratedTextsManager {

    private static final Object SAVE_LOCK = new Object();

    private static File file;
    private static YamlConfiguration generatedTexts;
    private static final Map<UUID, TextInstance> CACHE = new HashMap<>();
    private static final Map<UUID, Cuboid> CUBOID_CACHE = new HashMap<>();

    private GeneratedTextsManager() {
    }

    public static void setUpManager() {
        TextGenerator plugin = TextGenerator.getInstance();
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        file = new File(plugin.getDataFolder(), "generatedTexts.yml");

        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create generatedTexts.yml", e);
            }
        }

        generatedTexts = YamlConfiguration.loadConfiguration(file);
        loadCache();
    }

    private static void loadCache() {
        CACHE.clear();
        CUBOID_CACHE.clear();
        ConfigurationSection root = generatedTexts.getConfigurationSection("");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                TextInstance instance = readTextInstanceFromYaml(uuid);
                if (instance != null) {
                    CACHE.put(uuid, instance);
                    if (instance.getTopLeftLocation() != null
                            && instance.getBottomRightLocation() != null
                            && instance.getTopLeftLocation().getWorld() != null
                            && instance.getBottomRightLocation().getWorld() != null) {
                        CUBOID_CACHE.put(uuid, new Cuboid(instance.getTopLeftLocation(), instance.getBottomRightLocation()));
                    }
                }
            } catch (Exception e) {
                TextGenerator.getInstance().getLogger().log(Level.WARNING,
                        "Skipping malformed generated text entry '" + key + "' in generatedTexts.yml", e);
            }
        }
    }

    private static void saveGeneratedTexts(boolean sync) {
        String snapshot = generatedTexts.saveToString();
        TextGenerator plugin = TextGenerator.getInstance();
        if (sync || !plugin.isEnabled()) {
            writeSnapshot(snapshot);
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> writeSnapshot(snapshot));
        }
    }

    public static void saveSync() {
        if (generatedTexts != null && file != null) {
            writeSnapshot(generatedTexts.saveToString());
        }
    }

    private static void writeSnapshot(String yamlContent) {
        synchronized (SAVE_LOCK) {
            try {
                Files.writeString(file.toPath(), yamlContent, StandardCharsets.UTF_8);
            } catch (IOException e) {
                TextGenerator.getInstance().getLogger().log(Level.SEVERE, "Could not save generatedTexts.yml", e);
            }
        }
    }

    public static void saveTextInstance(TextInstance textInstance) {
        saveTextInstance(textInstance, false);
    }

    public static void saveTextInstance(TextInstance textInstance, boolean sync) {
        UUID savedTextUUID = textInstance.getUuid() == null ? UUID.randomUUID() : textInstance.getUuid();
        textInstance.setUuid(savedTextUUID);

        generatedTexts.set(savedTextUUID + ".text", textInstance.getText());
        generatedTexts.set(savedTextUUID + ".middleLocation", getSavedLocation(textInstance.getMiddleLocation()));
        generatedTexts.set(savedTextUUID + ".topLeftLocation", getSavedLocation(textInstance.getTopLeftLocation()));
        generatedTexts.set(savedTextUUID + ".bottomRightLocation", getSavedLocation(textInstance.getBottomRightLocation()));
        generatedTexts.set(savedTextUUID + ".direction", textInstance.getDirection().toString());
        generatedTexts.set(savedTextUUID + ".block", textInstance.getBlock().toString());
        generatedTexts.set(savedTextUUID + ".fontName", textInstance.getFontName());
        generatedTexts.set(savedTextUUID + ".fontSize", textInstance.getFontSize());
        generatedTexts.set(savedTextUUID + ".fontStyle", FileUtil.fromFontStyleIntToString(textInstance.getFontStyle()));
        generatedTexts.set(savedTextUUID + ".underline", textInstance.isUnderline());
        generatedTexts.set(savedTextUUID + ".lineSpacing", textInstance.getLineSpacing());

        TextInstance cachedCopy = textInstance.clone();
        cachedCopy.setPreviousTextInstance(null);
        CACHE.put(savedTextUUID, cachedCopy);
        if (cachedCopy.getTopLeftLocation() != null
                && cachedCopy.getBottomRightLocation() != null
                && cachedCopy.getTopLeftLocation().getWorld() != null
                && cachedCopy.getBottomRightLocation().getWorld() != null) {
            CUBOID_CACHE.put(savedTextUUID, new Cuboid(cachedCopy.getTopLeftLocation(), cachedCopy.getBottomRightLocation()));
        }

        saveGeneratedTexts(sync);
    }

    public static TextInstance getTextInstance(UUID uuid) {
        TextInstance cached = CACHE.get(uuid);
        if (cached == null) {
            cached = readTextInstanceFromYaml(uuid);
            if (cached == null) {
                return null;
            }
            CACHE.put(uuid, cached);
        }
        TextInstance editable = cached.clone();
        editable.setPreviousTextInstance(cached.clone());
        return editable;
    }

    private static TextInstance readTextInstanceFromYaml(UUID uuid) {
        String text = generatedTexts.getString(uuid + ".text");
        String middleRaw = generatedTexts.getString(uuid + ".middleLocation");
        String topLeftRaw = generatedTexts.getString(uuid + ".topLeftLocation");
        String bottomRightRaw = generatedTexts.getString(uuid + ".bottomRightLocation");
        String directionRaw = generatedTexts.getString(uuid + ".direction");
        String blockRaw = generatedTexts.getString(uuid + ".block");
        String fontStyleRaw = generatedTexts.getString(uuid + ".fontStyle");

        if (text == null || middleRaw == null || topLeftRaw == null || bottomRightRaw == null
                || directionRaw == null || blockRaw == null) {
            return null;
        }

        Location middle = getLocationFromSavedString(middleRaw);
        Location topLeft = getLocationFromSavedString(topLeftRaw);
        Location bottomRight = getLocationFromSavedString(bottomRightRaw);
        if (middle == null || topLeft == null || bottomRight == null) {
            return null;
        }

        Block block = Block.fromName(blockRaw);
        if (block == null) {
            block = Block.getDefaultBlock();
        }

        return TextInstance.getTextInstanceBuilder()
                .withUuid(uuid)
                .withText(text)
                .withMiddleLocation(middle)
                .withTopLeftLocation(topLeft)
                .withBottomRightLocation(bottomRight)
                .withDirection(Direction.valueOf(directionRaw))
                .withBlock(block)
                .withFontName(FontManager.resolveRenderableFontName(generatedTexts.getString(uuid + ".fontName")))
                .withFontSize(generatedTexts.getInt(uuid + ".fontSize", 15))
                .withFontStyle(FileUtil.fromFontStyleStringToInt(fontStyleRaw))
                .withUnderline(generatedTexts.getBoolean(uuid + ".underline"))
                .withLineSpacing(generatedTexts.getInt(uuid + ".lineSpacing", 2))
                .build();
    }

    public static Set<UUID> getUUIDs() {
        return new HashSet<>(CACHE.keySet());
    }

    public static Map<UUID, Cuboid> getCachedCuboids() {
        return Collections.unmodifiableMap(CUBOID_CACHE);
    }

    public static List<String> getAllTextStrings() {
        List<String> texts = new ArrayList<>(CACHE.size());
        for (TextInstance instance : CACHE.values()) {
            if (instance.getText() != null) {
                texts.add(instance.getText());
            }
        }
        return texts;
    }

    public static void removeTextInstance(UUID uuid) {
        if (uuid == null) {
            return;
        }
        CACHE.remove(uuid);
        CUBOID_CACHE.remove(uuid);
        generatedTexts.set(uuid.toString(), null);
        saveGeneratedTexts(false);
    }

    public static YamlConfiguration getGeneratedTexts() {
        return generatedTexts;
    }

    private static String getSavedLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            return "";
        }
        return location.getWorld().getName() + "," + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
    }

    private static Location getLocationFromSavedString(String string) {
        if (string == null || string.isEmpty()) {
            return null;
        }
        String[] info = string.split(",");
        if (info.length < 4) {
            return null;
        }
        World world = Bukkit.getWorld(info[0]);
        if (world == null) {
            return null;
        }
        int x = Integer.parseInt(info[1]);
        int y = Integer.parseInt(info[2]);
        int z = Integer.parseInt(info[3]);
        return new Location(world, x, y, z);
    }
}
