package de.philw.textgenerator.ui.value;

import de.philw.textgenerator.utils.SkullData;

public enum Font {

    ARIAL("Arial", SkullData.ARIAL, "Liberation Sans"),
    COURIER_NEW("Courier New", SkullData.COURIER_NEW, "Liberation Mono"),
    FORTE("Forte", SkullData.FORTE, "Lobster"),
    IMPACT("Impact", SkullData.IMPACT, "Anton"),
    JOKERMAN("Jokerman", SkullData.JOKERMAN, "Bangers"),
    PAPYRUS("Papyrus", SkullData.PAPYRUS, "Cinzel"),
    RAVIE("Ravie", SkullData.RAVIE, "Bungee"),
    TIMES_NEW_ROMAN("Times New Roman", SkullData.TIMES_NEW_ROMAN, "Liberation Serif"),
    VIVALDI("Vivaldi", SkullData.VIVALDI, "Pacifico");

    private final String fontName;
    private final String skullData;
    private final String bundledFallbackFamily;

    Font(String fontName, String skullData, String bundledFallbackFamily) {
        this.fontName = fontName;
        this.skullData = skullData;
        this.bundledFallbackFamily = bundledFallbackFamily;
    }

    public String getSkullData() {
        return skullData;
    }

    public String getFontName() {
        return fontName;
    }

    public String getBundledFallbackFamily() {
        return bundledFallbackFamily;
    }
}
