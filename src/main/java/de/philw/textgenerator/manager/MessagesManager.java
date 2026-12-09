package de.philw.textgenerator.manager;

import de.philw.textgenerator.TextGenerator;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

public final class MessagesManager {

    private static YamlConfiguration messages;

    private MessagesManager() {
    }

    public static void setUpManager() {
        TextGenerator plugin = TextGenerator.getInstance();
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }

        messages = YamlConfiguration.loadConfiguration(file);

        // Merge missing keys from bundled defaults so servers upgrading from v1 get new messages
        try (InputStream defaultStream = plugin.getResource("messages.yml")) {
            if (defaultStream != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
                boolean changed = false;
                for (String key : defaults.getKeys(true)) {
                    if (!defaults.isConfigurationSection(key) && !messages.isSet(key)) {
                        messages.set(key, defaults.get(key));
                        changed = true;
                    }
                }
                if (changed) {
                    messages.save(file);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not update messages.yml with defaults", e);
        }
    }

    public static String getMessage(String path, Object... replace) {
        String resolved = getMessageWithoutColorCodes(path, 0, replace);
        if (resolved == null) {
            return ChatColor.RED + "[TextGenerator] Missing message: " + path;
        }
        return ChatColor.translateAlternateColorCodes('&', resolved);
    }

    private static String getMessageWithoutColorCodes(String path, int depth, Object... replace) {
        if (messages == null || !messages.isSet(path) || depth > 8) {
            return null;
        }
        String raw = messages.getString(path);
        if (raw == null) {
            return null;
        }

        String formatted = formatPlaceholders(raw, replace);
        if (!formatted.contains("♦")) {
            return formatted;
        }

        String[] parts = formatted.split("♦", -1);
        StringBuilder result = new StringBuilder(formatted.length() + 16);
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            if (i % 2 == 1 && messages.isSet(part)) {
                String nested = getMessageWithoutColorCodes(part, depth + 1);
                result.append(nested != null ? nested : part);
            } else {
                result.append(part);
            }
        }
        return result.toString();
    }

    private static String formatPlaceholders(String template, Object... replace) {
        if (replace == null || replace.length == 0) {
            return template;
        }
        String result = template;
        for (int i = 0; i < replace.length; i++) {
            String replacement = replace[i] == null ? "" : String.valueOf(replace[i]);
            result = result.replace("{" + i + "}", replacement);
        }
        return result;
    }
}
