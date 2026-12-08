package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.Font;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.UIUtil;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Objects;

public class FontSearchUI extends SearchUI {

    public FontSearchUI(Player player) {
        super(ChatColor.GREEN + "Select a font", "Search a font...", player);
    }

    @Override
    public ArrayList<ItemStack> getSearchedItems(String searched) {
        String query = searched.toLowerCase(Locale.ROOT);
        ArrayList<ItemStack> results = new ArrayList<>();
        for (Font font : Font.getAvailableFonts()) {
            if (font.getFontName().toLowerCase(Locale.ROOT).contains(query)) {
                results.add(getFontItemStack(font));
            }
        }
        return results;
    }

    @Override
    public void updateAllItems() {
        allItems.clear();
        for (Font font : Font.getAvailableFonts()) {
            allItems.add(getFontItemStack(font));
        }
    }

    private ItemStack getFontItemStack(Font font) {
        String fontName = font.getFontName();
        ItemStack itemStack = UIUtil.getSkullByString(font.getSkullData());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + fontName);

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        String activeFont = edited != null
                ? edited.getTextInstance().getFontName()
                : PlayerSettingsManager.getFontName(uuid);

        if (Objects.equals(fontName, activeFont)) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the font of your current edited text to " + fontName
                    : "Click to change the default font to " + fontName));
        }

        String data = SearchUI.FONT_SEARCH_UI + ";" + fontName;
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
