package de.philw.textgenerator.ui.value;

import de.philw.textgenerator.manager.FontManager;
import de.philw.textgenerator.utils.SkullData;

import java.util.ArrayList;
import java.util.List;

public enum Font {

    DEJAVU_SANS("DejaVu Sans", SkullData.ARIAL),
    DEJAVU_SERIF("DejaVu Serif", SkullData.TIMES_NEW_ROMAN),
    DEJAVU_SANS_MONO("DejaVu Sans Mono", SkullData.COURIER_NEW),
    ARIAL("Arial", SkullData.ARIAL),
    COURIER_NEW("Courier New", SkullData.COURIER_NEW),
    FORTE("Forte", SkullData.FORTE),
    IMPACT("Impact", SkullData.IMPACT),
    JOKERMAN("Jokerman", SkullData.JOKERMAN),
    PAPYRUS("Papyrus", SkullData.PAPYRUS),
    RAVIE("Ravie", SkullData.RAVIE),
    TIMES_NEW_ROMAN("Times New Roman", SkullData.TIMES_NEW_ROMAN),
    VIVALDI("Vivaldi", SkullData.VIVALDI);

    private final String skullData;
    private final String fontName;

    Font(String fontName, String skullData) {
        this.skullData = skullData;
        this.fontName = fontName;
    }

    public String getSkullData() {
        return skullData;
    }

    public String getFontName() {
        return fontName;
    }

    /**
     * Returns only fonts genuinely installed/bundled on this server so Linux hosts
     * never show broken Windows-only fonts that all render identically.
     */
    public static List<Font> getAvailableFonts() {
        List<Font> available = new ArrayList<>();
        for (Font font : values()) {
            if (FontManager.isAvailableOnHost(font.getFontName())) {
                available.add(font);
            }
        }
        if (available.isEmpty()) {
            available.add(DEJAVU_SANS);
        }
        return available;
    }
}
