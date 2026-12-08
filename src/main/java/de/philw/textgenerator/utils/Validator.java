package de.philw.textgenerator.utils;

import de.philw.textgenerator.manager.FontManager;
import de.philw.textgenerator.ui.value.Block;
import de.philw.textgenerator.ui.value.FontSize;
import de.philw.textgenerator.ui.value.LineSpacing;
import de.philw.textgenerator.ui.value.PlacementRange;

public final class Validator {

    private Validator() {
    }

    public static boolean isValidFont(String font) {
        return FontManager.isValidFont(font);
    }

    public static boolean isValidBlock(String block) {
        return Block.fromName(block) != null;
    }

    public static boolean isValidFontSize(String size) {
        if (isNoInteger(size)) return false;
        int integer = Integer.parseInt(size);
        return integer >= FontSize.getMinFontSize() && integer <= FontSize.getMaxFontSize();
    }

    public static boolean isNoInteger(String integer) {
        if (integer == null) return true;
        try {
            Integer.parseInt(integer);
            return false;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    public static boolean isValidFontStyle(String fontStyle) {
        if (fontStyle == null) return false;
        return fontStyle.equalsIgnoreCase("Bold") || fontStyle.equalsIgnoreCase("Italic")
                || fontStyle.equalsIgnoreCase("BoldItalic") || fontStyle.equalsIgnoreCase("Plain");
    }

    public static boolean isNoValidBoolean(String bool) {
        if (bool == null) return true;
        return !bool.trim().equalsIgnoreCase("true") && !bool.trim().equalsIgnoreCase("false");
    }

    public static boolean isValidLineSpacing(String lineSpacing) {
        if (isNoInteger(lineSpacing)) return false;
        int number = Integer.parseInt(lineSpacing);
        return number >= LineSpacing.getMinLineSpacing() && number <= LineSpacing.getMaxLineSpacing();
    }

    public static boolean isValidPlacementRange(String placementRange) {
        if (isNoInteger(placementRange)) return false;
        int number = Integer.parseInt(placementRange);
        return number >= PlacementRange.getMinPlaceRange() && number <= PlacementRange.getMaxPlaceRange();
    }
}
