package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.FontSize;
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

public class FontSizeSearchUI extends SearchUI {

    public FontSizeSearchUI(Player player) {
        super(ChatColor.GREEN + "Select size", "Search a font size...", player);
    }

    @Override
    public ArrayList<ItemStack> getSearchedItems(String searched) {
        String query = searched.toUpperCase(Locale.ROOT);
        ArrayList<ItemStack> results = new ArrayList<>();
        for (FontSize fontSize : FontSize.values()) {
            for (String searchKeyword : fontSize.getSearchKeywords()) {
                if (searchKeyword.contains(query)) {
                    results.add(getFontSizeItemStack(fontSize));
                    break;
                }
            }
        }
        return results;
    }

    @Override
    public void updateAllItems() {
        allItems.clear();
        for (FontSize fontSize : FontSize.values()) {
            allItems.add(getFontSizeItemStack(fontSize));
        }
    }

    private ItemStack getFontSizeItemStack(FontSize fontSize) {
        int size = fontSize.getNumber();
        ItemStack itemStack = UIUtil.getSkullByString(fontSize.getSkullData());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + String.valueOf(size));

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        int activeSize = edited != null
                ? edited.getTextInstance().getFontSize()
                : PlayerSettingsManager.getFontSize(uuid);

        if (size == activeSize) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the font size of your current edited text to " + size
                    : "Click to change the default font size to " + size));
        }

        String data = SearchUI.FONT_SIZE_SEARCH_UI + ";" + size;
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
