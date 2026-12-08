package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.LineSpacing;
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

public class LineSpacingSearchUI extends SearchUI {

    public LineSpacingSearchUI(Player player) {
        super(ChatColor.GREEN + "Select a line spacing", "Search a line spacing...", player);
    }

    @Override
    public ArrayList<ItemStack> getSearchedItems(String searched) {
        String query = searched.toUpperCase(Locale.ROOT);
        ArrayList<ItemStack> results = new ArrayList<>();
        for (LineSpacing lineSpacing : LineSpacing.values()) {
            for (String searchKeyword : lineSpacing.getSearchKeywords()) {
                if (searchKeyword.contains(query)) {
                    results.add(getLineSpacingItemStack(lineSpacing));
                    break;
                }
            }
        }
        return results;
    }

    @Override
    public void updateAllItems() {
        allItems.clear();
        for (LineSpacing lineSpacing : LineSpacing.values()) {
            allItems.add(getLineSpacingItemStack(lineSpacing));
        }
    }

    private ItemStack getLineSpacingItemStack(LineSpacing lineSpacing) {
        int lineSpacingNumber = lineSpacing.getNumber();
        ItemStack itemStack = UIUtil.getSkullByString(lineSpacing.getSkullData());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + String.valueOf(lineSpacingNumber));

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        int activeSpacing = edited != null
                ? edited.getTextInstance().getLineSpacing()
                : PlayerSettingsManager.getLineSpacing(uuid);

        if (lineSpacingNumber == activeSpacing) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the line spacing of your current edited text to " + lineSpacingNumber
                    : "Click to change the default line spacing to " + lineSpacingNumber));
        }

        String data = SearchUI.LINE_SPACING_SEARCH_UI + ";" + lineSpacingNumber;
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
