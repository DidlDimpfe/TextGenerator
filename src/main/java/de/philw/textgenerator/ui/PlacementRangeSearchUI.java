package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.PlacementRange;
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

public class PlacementRangeSearchUI extends SearchUI {

    public PlacementRangeSearchUI(Player player) {
        super(ChatColor.GREEN + "Select a placement range", "Search a placement range...", player);
    }

    @Override
    public ArrayList<ItemStack> getSearchedItems(String searched) {
        String query = searched.toUpperCase(Locale.ROOT);
        ArrayList<ItemStack> results = new ArrayList<>();
        for (PlacementRange placementRange : PlacementRange.values()) {
            for (String searchKeyword : placementRange.getSearchKeywords()) {
                if (searchKeyword.contains(query)) {
                    results.add(getPlacementRangeItemStack(placementRange));
                    break;
                }
            }
        }
        return results;
    }

    @Override
    public void updateAllItems() {
        allItems.clear();
        for (PlacementRange placementRange : PlacementRange.values()) {
            allItems.add(getPlacementRangeItemStack(placementRange));
        }
    }

    private ItemStack getPlacementRangeItemStack(PlacementRange placementRange) {
        int size = placementRange.getNumber();
        ItemStack itemStack = UIUtil.getSkullByString(placementRange.getSkullData());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + String.valueOf(size));

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        int activeRange = edited != null
                ? edited.getTextInstance().getPlacementRange()
                : PlayerSettingsManager.getPlacementRange(uuid);

        if (size == activeRange) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the placement range of your current edited text to " + size
                    : "Click to change the default placement range to " + size));
        }

        String data = SearchUI.PLACEMENT_RANGE_SEARCH_UI + ";" + size;
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
