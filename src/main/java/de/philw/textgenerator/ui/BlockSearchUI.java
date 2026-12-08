package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.Block;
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

public class BlockSearchUI extends SearchUI {

    public BlockSearchUI(Player player) {
        super(ChatColor.GREEN + "Select a block", "Search a block...", player);
    }

    @Override
    public ArrayList<ItemStack> getSearchedItems(String searched) {
        String queryUpper = searched.toUpperCase(Locale.ROOT);
        String queryLower = searched.toLowerCase(Locale.ROOT);
        ArrayList<ItemStack> results = new ArrayList<>();
        for (Block block : Block.values()) {
            if (block.name().contains(queryUpper) || block.getDisplay().toLowerCase(Locale.ROOT).contains(queryLower)) {
                results.add(getBlockItemStack(block));
            }
        }
        return results;
    }

    @Override
    public void updateAllItems() {
        allItems.clear();
        for (Block block : Block.values()) {
            allItems.add(getBlockItemStack(block));
        }
    }

    private ItemStack getBlockItemStack(Block block) {
        ItemStack itemStack = new ItemStack(block.getMaterial());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        String display = block.getDisplay();
        itemMeta.setDisplayName(ChatColor.GREEN + display);

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        boolean isSelected = edited != null
                ? block.equals(edited.getTextInstance().getBlock())
                : block.equals(PlayerSettingsManager.getBlock(uuid));

        if (isSelected) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the block of your current edited text to " + display
                    : "Click to change the default block to " + display));
        }

        String data = SearchUI.BLOCK_SEARCH_UI + ";" + block.name();
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
