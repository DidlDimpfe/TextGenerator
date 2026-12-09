package de.philw.textgenerator.utils;

import java.awt.Font;

public final class FileUtil {

    private FileUtil() {
    }

    public static String fromFontStyleIntToString(int fontStyle) {
        if (fontStyle == Font.BOLD) return "Bold";
        if (fontStyle == Font.ITALIC) return "Italic";
        if (fontStyle == (Font.BOLD | Font.ITALIC)) return "BoldItalic";
        return "Plain";
    }

    public static int fromFontStyleStringToInt(String fontStyle) {
        if (fontStyle == null) return Font.PLAIN;
        if (fontStyle.equalsIgnoreCase("Bold")) return Font.BOLD;
        if (fontStyle.equalsIgnoreCase("Italic")) return Font.ITALIC;
        if (fontStyle.equalsIgnoreCase("BoldItalic")) return Font.BOLD | Font.ITALIC;
        return Font.PLAIN;
    }
}
