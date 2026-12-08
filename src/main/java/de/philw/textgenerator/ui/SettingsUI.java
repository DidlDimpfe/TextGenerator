package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.utils.SkullData;
import de.philw.textgenerator.utils.UIUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Objects;

public class SettingsUI {

    protected static final String SETTINGS_TITLE = ChatColor.GREEN + "TextGenerator settings";
    protected static final String EDIT_MENU_TITLE = ChatColor.GREEN + "TextGenerator edit menu";

    protected static final int FONT_SIZE_INDEX = 9;
    protected static final int FONT_INDEX = 10;
    protected static final int BLOCKS_INDEX = 11;
    protected static final int FONT_STYLE_INDEX = 12;
    protected static final int LINE_SPACING_INDEX = 13;
    protected static final int PLACE_RANGE_INDEX = 14;
    protected static final int DRAG_TO_MOVE_INDEX = 15;
    protected static final int UNDERLINE_INDEX = 16;
    private static final int[] SPACE_INDEXES = {0, 1, 2, 3, 4, 5, 6, 7, 8, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26};

    private final Player player;

    public SettingsUI(Player player) {
        this.player = player;
        Inventory inventory = Bukkit.createInventory(null, 27, isEditMode() ? EDIT_MENU_TITLE : SETTINGS_TITLE);

        inventory.setItem(FONT_SIZE_INDEX, getFontSizeItemStack());
        inventory.setItem(LINE_SPACING_INDEX, getLineSpacingItemStack());
        inventory.setItem(BLOCKS_INDEX, getChangeBlocksItemStack());
        inventory.setItem(DRAG_TO_MOVE_INDEX, getDragToMoveItemStack());
        inventory.setItem(PLACE_RANGE_INDEX, getPlacementRangeItemStack());
        inventory.setItem(FONT_STYLE_INDEX, getFontStyleItemStack());
        inventory.setItem(UNDERLINE_INDEX, getUnderlineItemStack());
        inventory.setItem(FONT_INDEX, getFontItemStack());

        ItemStack filler = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = Objects.requireNonNull(filler.getItemMeta());
        fillerMeta.setDisplayName(" ");
        filler.setItemMeta(fillerMeta);
        for (int spaceIndex : SPACE_INDEXES) {
            inventory.setItem(spaceIndex, filler);
        }

        player.openInventory(inventory);
    }

    private boolean isEditMode() {
        return TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().containsKey(player.getUniqueId());
    }

    private ItemStack getFontSizeItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.FONT_SIZE);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Font size");
        itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, isEditMode()
                ? "Change the size of your current edited text"
                : "Change the default size of your texts"));
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack getLineSpacingItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.LINE_SPACING);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Line spacing");
        itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, isEditMode()
                ? "Change the distance between lines of your current edited text"
                : "Change the default distance between lines"));
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack getChangeBlocksItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.CHANGE_BLOCKS);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Block");
        itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, isEditMode()
                ? "Change the block your current edited text consists of"
                : "Change the default block your texts consist of"));
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack getDragToMoveItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.DRAG_TO_MOVE);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Drag to move");
        List<String> carefulLore = UIUtil.getLore(ChatColor.RED,
                "Careful: Enabling this feature with a text containing many blocks can cause lag!");
        carefulLore.add("");
        if (isEditMode()) {
            boolean active = TextGenerator.getInstance().getTextGeneratorCommand()
                    .getCurrentEditedTexts().get(player.getUniqueId()).getTextInstance().isDragToMove();
            if (active) {
                itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, "Click to stop your current edited text following your view"));
            } else {
                carefulLore.addAll(UIUtil.getLore(ChatColor.YELLOW, "Click to make your current edited text follow your view"));
                itemMeta.setLore(carefulLore);
            }
        } else {
            if (PlayerSettingsManager.isDragToMove(player.getUniqueId())) {
                itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, "Click to stop default texts following your view"));
            } else {
                carefulLore.addAll(UIUtil.getLore(ChatColor.YELLOW, "Click to make default texts follow your view"));
                itemMeta.setLore(carefulLore);
            }
        }
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack getPlacementRangeItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.PLACE_RANGE);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Placement range");
        itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, isEditMode()
                ? "Change the distance between you and your current edited text"
                : "Change the default distance between you and the text"));
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack getFontStyleItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.FONT_STYLE);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Font style");
        itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, isEditMode()
                ? "Change the font style of your current edited text"
                : "Change the default font style"));
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack getUnderlineItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.UNDERLINE);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Underline");
        if (isEditMode()) {
            boolean underline = TextGenerator.getInstance().getTextGeneratorCommand()
                    .getCurrentEditedTexts().get(player.getUniqueId()).getTextInstance().isUnderline();
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, underline
                    ? "Click to remove the underline of your current edited text"
                    : "Click to add underline to your current edited text"));
        } else {
            boolean underline = PlayerSettingsManager.isUnderline(player.getUniqueId());
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, underline
                    ? "Click to remove underline from your default texts"
                    : "Click to add underline from your default texts"));
        }
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack getFontItemStack() {
        ItemStack itemStack = UIUtil.getSkullByString(SkullData.FONT);
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + "Font");
        itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, isEditMode()
                ? "Change the font of your current edited text"
                : "Change the default font"));
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
