package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.FontStyle;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.FileUtil;
import de.philw.textgenerator.utils.UIUtil;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class FontStyleSearchUI extends SearchUI<FontStyle> {

    public FontStyleSearchUI(Player player) {
        super(ChatColor.GREEN + "Select a font style", "Search a font style...", player);
    }

    @Override
    protected List<FontStyle> getFilteredEntries(String query) {
        FontStyle[] all = FontStyle.values();
        if (query.isEmpty()) {
            return Arrays.asList(all);
        }
        String lower = query.toLowerCase(Locale.ROOT);
        List<FontStyle> results = new ArrayList<>();
        for (FontStyle fontStyle : all) {
            if (fontStyle.getDisplay().toLowerCase(Locale.ROOT).contains(lower)) {
                results.add(fontStyle);
            }
        }
        return results;
    }

    @Override
    protected ItemStack buildItemStack(FontStyle fontStyle) {
        String fontStyleDisplay = fontStyle.getDisplay();
        ItemStack itemStack = UIUtil.getSkullByString(fontStyle.getSkullData());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + fontStyleDisplay);
        int fontStyleInNumber = FileUtil.fromFontStyleStringToInt(fontStyle.getSavedInFile());

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        int activeStyle = edited != null
                ? edited.getTextInstance().getFontStyle()
                : PlayerSettingsManager.getFontStyle(uuid);

        if (fontStyleInNumber == activeStyle) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the font style of your current edited text to " + fontStyleDisplay
                    : "Click to change the default font style to " + fontStyleDisplay));
        }

        String data = SearchUI.FONT_STYLE_SEARCH_UI + ";" + fontStyle.getSavedInFile();
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
