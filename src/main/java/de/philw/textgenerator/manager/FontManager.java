package de.philw.textgenerator.manager;

import de.philw.textgenerator.TextGenerator;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/**
 * Loads bundled open-source TTF fonts so TextGenerator works identically on Linux, macOS,
 * and Windows servers, and maps legacy Windows font names cleanly when absent.
 */
public final class FontManager {

    private static final String[] BUNDLED_FONT_FILES = {
            "fonts/DejaVuSans.ttf",
            "fonts/DejaVuSerif.ttf",
            "fonts/DejaVuSansMono.ttf"
    };

    private static final Map<String, String> LEGACY_FALLBACKS = new HashMap<>();
    private static Set<String> availableFontFamilies = Collections.emptySet();
    private static Map<String, String> canonicalByLower = Collections.emptyMap();

    static {
        LEGACY_FALLBACKS.put("arial", "DejaVu Sans");
        LEGACY_FALLBACKS.put("impact", "DejaVu Sans");
        LEGACY_FALLBACKS.put("times new roman", "DejaVu Serif");
        LEGACY_FALLBACKS.put("papyrus", "DejaVu Serif");
        LEGACY_FALLBACKS.put("vivaldi", "DejaVu Serif");
        LEGACY_FALLBACKS.put("forte", "DejaVu Serif");
        LEGACY_FALLBACKS.put("jokerman", "DejaVu Sans");
        LEGACY_FALLBACKS.put("ravie", "DejaVu Sans");
        LEGACY_FALLBACKS.put("courier new", "DejaVu Sans Mono");
    }

    private FontManager() {
    }

    public static void setUpManager() {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        TextGenerator plugin = TextGenerator.getInstance();

        for (String resourcePath : BUNDLED_FONT_FILES) {
            try (InputStream stream = plugin.getResource(resourcePath)) {
                if (stream == null) {
                    continue;
                }
                Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
                ge.registerFont(font);
            } catch (FontFormatException | IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not load bundled font " + resourcePath, e);
            }
        }

        refreshAvailableFonts();
    }

    private static void refreshAvailableFonts() {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        Set<String> names = new HashSet<>();
        Map<String, String> lowerMap = new HashMap<>();
        for (String family : ge.getAvailableFontFamilyNames()) {
            names.add(family);
            lowerMap.put(family.toLowerCase(Locale.ROOT), family);
        }
        availableFontFamilies = Collections.unmodifiableSet(names);
        canonicalByLower = Collections.unmodifiableMap(lowerMap);
    }

    public static boolean isAvailableOnHost(String fontName) {
        if (fontName == null || fontName.isBlank()) {
            return false;
        }
        return canonicalByLower.containsKey(fontName.toLowerCase(Locale.ROOT));
    }

    /**
     * Checks whether a font name is usable (installed on host, bundled, or mapped via a known fallback).
     */
    public static boolean isValidFont(String fontName) {
        if (fontName == null || fontName.isBlank()) {
            return false;
        }
        String lower = fontName.toLowerCase(Locale.ROOT);
        if (canonicalByLower.containsKey(lower)) {
            return true;
        }
        String fallback = LEGACY_FALLBACKS.get(lower);
        return fallback != null && canonicalByLower.containsKey(fallback.toLowerCase(Locale.ROOT));
    }

    /**
     * Resolves a requested font name to a guaranteed renderable font family on the current OS.
     */
    public static String resolveRenderableFontName(String requested) {
        if (requested != null && !requested.isBlank()) {
            String lower = requested.toLowerCase(Locale.ROOT);
            String exact = canonicalByLower.get(lower);
            if (exact != null) {
                return exact;
            }
            String fallback = LEGACY_FALLBACKS.get(lower);
            if (fallback != null) {
                String resolvedFallback = canonicalByLower.get(fallback.toLowerCase(Locale.ROOT));
                if (resolvedFallback != null) {
                    return resolvedFallback;
                }
            }
        }
        if (canonicalByLower.containsKey("dejavu sans")) {
            return canonicalByLower.get("dejavu sans");
        }
        return Font.SANS_SERIF;
    }

    public static String getDefaultFontName() {
        if (canonicalByLower.containsKey("dejavu sans")) {
            return canonicalByLower.get("dejavu sans");
        }
        if (canonicalByLower.containsKey("arial")) {
            return canonicalByLower.get("arial");
        }
        return Font.SANS_SERIF;
    }

    public static Set<String> getAvailableFontFamilies() {
        return availableFontFamilies;
    }
}
