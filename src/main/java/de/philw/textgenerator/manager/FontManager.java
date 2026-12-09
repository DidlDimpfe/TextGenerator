package de.philw.textgenerator.manager;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.utils.SkullData;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Registers 9 bundled open-source (SIL OFL) TTF fonts paired 1:1 with the 9 classic TextGenerator
 * UI fonts (Arial, Courier New, Forte, Impact, Jokerman, Papyrus, Ravie, Times New Roman, Vivaldi),
 * plus any custom .ttf/.otf files dropped into plugins/TextGenerator/fonts/.
 *
 * If the exact classic font is installed on the host OS (e.g. Windows) or provided in the custom
 * fonts folder, it is used directly; otherwise the metric-/style-matched bundled SIL OFL font
 * renders seamlessly on Linux and macOS.
 */
public final class FontManager {

    private static final String[] BUNDLED_FONT_FILES = {
            "fonts/LiberationSans.ttf",
            "fonts/LiberationSerif.ttf",
            "fonts/LiberationMono.ttf",
            "fonts/Anton.ttf",
            "fonts/Cinzel.ttf",
            "fonts/Pacifico.ttf",
            "fonts/Lobster.ttf",
            "fonts/Bangers.ttf",
            "fonts/Bungee.ttf"
    };

    private static final Map<String, String> BUNDLED_FALLBACKS = new HashMap<>();
    private static final Map<String, String> CLASSIC_CANONICAL = new HashMap<>();
    private static Set<String> availableFontFamilies = Collections.emptySet();
    private static Map<String, String> canonicalByLower = Collections.emptyMap();
    private static List<FontOption> selectableFonts = Collections.emptyList();

    static {
        for (de.philw.textgenerator.ui.value.Font preset : de.philw.textgenerator.ui.value.Font.values()) {
            String lower = preset.getFontName().toLowerCase(Locale.ROOT);
            CLASSIC_CANONICAL.put(lower, preset.getFontName());
            BUNDLED_FALLBACKS.put(lower, preset.getBundledFallbackFamily());
        }
    }

    private FontManager() {
    }

    public static void setUpManager() {
        TextGenerator plugin = TextGenerator.getInstance();
        File customFontsDir = new File(plugin.getDataFolder(), "fonts");
        initialize(customFontsDir, plugin.getLogger());
    }

    public static void initialize(File customFontsDir, Logger logger) {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();

        // 1. Register the 9 bundled SIL OFL fonts from the plugin JAR
        for (String resourcePath : BUNDLED_FONT_FILES) {
            try (InputStream stream = FontManager.class.getResourceAsStream("/" + resourcePath)) {
                if (stream == null) {
                    if (logger != null) {
                        logger.warning("Bundled font missing from JAR: " + resourcePath);
                    }
                    continue;
                }
                Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
                ge.registerFont(font);
            } catch (FontFormatException | IOException e) {
                if (logger != null) {
                    logger.log(Level.WARNING, "Could not load bundled font " + resourcePath, e);
                }
            }
        }

        // 2. Auto-load any custom .ttf / .otf fonts from plugins/TextGenerator/fonts/
        List<String> customFamilies = new ArrayList<>();
        if (customFontsDir != null) {
            if (!customFontsDir.exists()) {
                customFontsDir.mkdirs();
            }
            File[] files = customFontsDir.listFiles((dir, name) -> {
                String lower = name.toLowerCase(Locale.ROOT);
                return lower.endsWith(".ttf") || lower.endsWith(".otf");
            });
            if (files != null) {
                for (File fontFile : files) {
                    try {
                        Font customFont = Font.createFont(Font.TRUETYPE_FONT, fontFile);
                        ge.registerFont(customFont);
                        customFamilies.add(customFont.getFamily());
                    } catch (FontFormatException | IOException e) {
                        if (logger != null) {
                            logger.log(Level.WARNING, "Could not load custom font " + fontFile.getName(), e);
                        }
                    }
                }
            }
        }

        refreshAvailableFonts(customFamilies);
    }

    private static void refreshAvailableFonts(List<String> customFamilies) {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        Set<String> names = new HashSet<>();
        Map<String, String> lowerMap = new HashMap<>();
        for (String family : ge.getAvailableFontFamilyNames()) {
            names.add(family);
            lowerMap.put(family.toLowerCase(Locale.ROOT), family);
        }
        availableFontFamilies = Collections.unmodifiableSet(names);
        canonicalByLower = Collections.unmodifiableMap(lowerMap);

        // Always expose the 9 classic v1 UI fonts with their exact original letter skulls,
        // plus any additional custom .ttf/.otf fonts dropped into plugins/TextGenerator/fonts/
        Map<String, FontOption> ordered = new LinkedHashMap<>();

        for (de.philw.textgenerator.ui.value.Font preset : de.philw.textgenerator.ui.value.Font.values()) {
            String key = preset.getFontName().toLowerCase(Locale.ROOT);
            ordered.put(key, new FontOption(preset.getFontName(), preset.getSkullData()));
        }

        customFamilies.sort(String.CASE_INSENSITIVE_ORDER);
        for (String custom : customFamilies) {
            String lower = custom.toLowerCase(Locale.ROOT);
            String canonical = canonicalByLower.getOrDefault(lower, custom);
            ordered.putIfAbsent(lower, new FontOption(canonical, SkullData.FONT));
        }

        selectableFonts = Collections.unmodifiableList(new ArrayList<>(ordered.values()));
    }

    public static List<FontOption> getSelectableFonts() {
        return selectableFonts;
    }

    public static boolean isAvailableOnHost(String fontName) {
        if (fontName == null || fontName.isBlank()) {
            return false;
        }
        return canonicalByLower.containsKey(fontName.toLowerCase(Locale.ROOT));
    }

    public static boolean isValidFont(String fontName) {
        if (fontName == null || fontName.isBlank()) {
            return false;
        }
        String lower = fontName.toLowerCase(Locale.ROOT);
        if (canonicalByLower.containsKey(lower)) {
            return true;
        }
        String fallback = BUNDLED_FALLBACKS.get(lower);
        return fallback != null && canonicalByLower.containsKey(fallback.toLowerCase(Locale.ROOT));
    }

    /**
     * Resolves a stored/configured font name to its canonical UI display name (e.g. "arial" -> "Arial"),
     * keeping the classic name intact in menus, configs, and saved texts even on Linux/macOS.
     */
    public static String resolveDisplayFontName(String requested) {
        if (requested != null && !requested.isBlank()) {
            String lower = requested.toLowerCase(Locale.ROOT);
            String classic = CLASSIC_CANONICAL.get(lower);
            if (classic != null) {
                return classic;
            }
            String exact = canonicalByLower.get(lower);
            if (exact != null) {
                return exact;
            }
        }
        return getDefaultFontName();
    }

    public static String resolveRenderableFontName(String requested) {
        if (requested != null && !requested.isBlank()) {
            String lower = requested.toLowerCase(Locale.ROOT);
            // Prefer exact host/custom font when installed (e.g. genuine Arial on Windows)
            String exact = canonicalByLower.get(lower);
            if (exact != null) {
                return exact;
            }
            // Transparently fall back to the bundled 1:1 SIL OFL equivalent on Linux/macOS
            String fallback = BUNDLED_FALLBACKS.get(lower);
            if (fallback != null) {
                String resolvedFallback = canonicalByLower.get(fallback.toLowerCase(Locale.ROOT));
                if (resolvedFallback != null) {
                    return resolvedFallback;
                }
            }
        }
        if (canonicalByLower.containsKey("liberation sans")) {
            return canonicalByLower.get("liberation sans");
        }
        return Font.SANS_SERIF;
    }

    public static String getDefaultFontName() {
        return de.philw.textgenerator.ui.value.Font.ARIAL.getFontName();
    }

    public static Set<String> getAvailableFontFamilies() {
        return availableFontFamilies;
    }

    public record FontOption(String fontName, String skullData) {
    }
}
