package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.utils.SkullData;
import de.philw.textgenerator.utils.UIUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Lazy-paginated search GUI: builds ItemStacks ONLY for the <= 45 entries visible on the active page.
 */
public abstract class SearchUI<T> {

    public static final int BLOCK_SEARCH_UI = 0;
    public static final int FONT_SIZE_SEARCH_UI = 1;
    public static final int LINE_SPACING_SEARCH_UI = 2;
    public static final int PLACEMENT_RANGE_SEARCH_UI = 3;
    public static final int FONT_STYLE_SEARCH_UI = 4;
    public static final int FONT_SEARCH_UI = 5;

    protected static final int SPACES = 45;
    protected static final int RETURN_ARROW_INDEX = 45;
    protected static final int PREVIOUS_PAGE_INDEX = 48;
    protected static final int NEXT_PAGE_INDEX = 50;
    protected static final int SEARCH_INDEX = 49;
    protected static final int[] SPACE_INDEXES = {46, 47, 51, 52, 53};

    protected final String inventoryDisplay;
    protected final String searchDisplayTitle;
    protected final Inventory inventory;
    protected final UUID uuid;

    protected List<T> filteredEntries = Collections.emptyList();
    protected int currentPage = 1;
    protected String currentSearch = "";

    public SearchUI(String inventoryDisplay, String searchDisplayTitle, Player player) {
        TextGenerator.getInstance().getSearchUIListener().addSearchUI(player.getUniqueId(), this);
        this.inventory = Bukkit.createInventory(null, 54, inventoryDisplay);
        this.inventoryDisplay = inventoryDisplay;
        this.searchDisplayTitle = searchDisplayTitle;
        this.uuid = player.getUniqueId();
        this.filteredEntries = getFilteredEntries("");

        // Return button
        ItemStack returnArrowItemStack = UIUtil.getSkullByString(SkullData.RETURN_ARROW);
        ItemMeta returnArrowItemMeta = Objects.requireNonNull(returnArrowItemStack.getItemMeta());
        returnArrowItemMeta.setDisplayName(ChatColor.GREEN + "Return");
        returnArrowItemMeta.setLore(Collections.singletonList(
                !TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().containsKey(player.getUniqueId())
                        ? ChatColor.YELLOW + "Click to go back to TextGenerator settings"
                        : ChatColor.YELLOW + "Click to go back to TextGenerator edit menu"
        ));
        returnArrowItemStack.setItemMeta(returnArrowItemMeta);
        inventory.setItem(RETURN_ARROW_INDEX, returnArrowItemStack);

        // Search button
        updateSearchItem("");

        // Bottom bar filler
        ItemStack filler = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = Objects.requireNonNull(filler.getItemMeta());
        fillerMeta.setDisplayName(" ");
        filler.setItemMeta(fillerMeta);
        for (int index : SPACE_INDEXES) {
            inventory.setItem(index, filler);
        }

        // Open page 1 (lazily builds only up to 45 ItemStacks)
        openPage(1);
        player.openInventory(inventory);
    }

    protected abstract List<T> getFilteredEntries(String query);

    protected abstract ItemStack buildItemStack(T entry);

    public int getMaxPage() {
        return UIUtil.getMaxPage(filteredEntries.size(), SPACES);
    }

    public void updatePageArrows() {
        int total = filteredEntries.size();
        int maxPage = UIUtil.getMaxPage(total, SPACES);

        ItemStack nextPageItemStack;
        if (UIUtil.isPageValid(total, currentPage + 1, SPACES)) {
            nextPageItemStack = UIUtil.getSkullByString(SkullData.NEXT_PAGE_ALLOWED);
            ItemMeta itemMeta = Objects.requireNonNull(nextPageItemStack.getItemMeta());
            itemMeta.setDisplayName(ChatColor.GREEN + "Next Page");
            List<String> lore = new ArrayList<>(4);
            lore.add(ChatColor.GRAY + "(" + currentPage + "/" + maxPage + ")");
            lore.add("");
            lore.add(ChatColor.AQUA + "Right click for max. page");
            lore.add(ChatColor.YELLOW + "Click to change page");
            itemMeta.setLore(lore);
            nextPageItemStack.setItemMeta(itemMeta);
        } else {
            nextPageItemStack = UIUtil.getSkullByString(SkullData.NEXT_PAGE_DISALLOWED);
            ItemMeta itemMeta = Objects.requireNonNull(nextPageItemStack.getItemMeta());
            itemMeta.setDisplayName(ChatColor.GREEN + "Next Page");
            List<String> lore = new ArrayList<>(3);
            lore.add(ChatColor.GRAY + "(" + currentPage + "/" + maxPage + ")");
            lore.add("");
            lore.add(ChatColor.RED + "You are on the max. page");
            itemMeta.setLore(lore);
            nextPageItemStack.setItemMeta(itemMeta);
        }

        ItemStack previousPageItemStack;
        if (UIUtil.isPageValid(total, currentPage - 1, SPACES)) {
            previousPageItemStack = UIUtil.getSkullByString(SkullData.PREVIOUS_PAGE_ALLOWED);
            ItemMeta itemMeta = Objects.requireNonNull(previousPageItemStack.getItemMeta());
            itemMeta.setDisplayName(ChatColor.GREEN + "Previous Page");
            List<String> lore = new ArrayList<>(4);
            lore.add(ChatColor.GRAY + "(" + currentPage + "/" + maxPage + ")");
            lore.add("");
            lore.add(ChatColor.AQUA + "Right click for min. page");
            lore.add(ChatColor.YELLOW + "Click to change page");
            itemMeta.setLore(lore);
            previousPageItemStack.setItemMeta(itemMeta);
        } else {
            previousPageItemStack = UIUtil.getSkullByString(SkullData.PREVIOUS_PAGE_DISALLOWED);
            ItemMeta itemMeta = Objects.requireNonNull(previousPageItemStack.getItemMeta());
            itemMeta.setDisplayName(ChatColor.GREEN + "Previous Page");
            List<String> lore = new ArrayList<>(3);
            lore.add(ChatColor.GRAY + "(" + currentPage + "/" + maxPage + ")");
            lore.add("");
            lore.add(ChatColor.RED + "You are on the min. page");
            itemMeta.setLore(lore);
            previousPageItemStack.setItemMeta(itemMeta);
        }

        inventory.setItem(NEXT_PAGE_INDEX, nextPageItemStack);
        inventory.setItem(PREVIOUS_PAGE_INDEX, previousPageItemStack);
    }

    public void search(String searched) {
        currentSearch = searched == null ? "" : searched.trim();
        updateSearchItem(currentSearch);
        filteredEntries = getFilteredEntries(currentSearch);
        openPage(1);
    }

    public void clearPage() {
        for (int i = 0; i < SPACES; i++) {
            inventory.setItem(i, null);
        }
    }

    public void openPage(int page) {
        int total = filteredEntries.size();
        if (total == 0) {
            clearPage();
            currentPage = 1;
            updatePageArrows();
            return;
        }
        if (!UIUtil.isPageValid(total, page, SPACES)) {
            return;
        }
        int start = (page - 1) * SPACES;
        int end = Math.min(start + SPACES, total);
        int slot = 0;
        for (int i = start; i < end; i++) {
            inventory.setItem(slot++, buildItemStack(filteredEntries.get(i)));
        }
        while (slot < SPACES) {
            inventory.setItem(slot++, null);
        }
        currentPage = page;
        updatePageArrows();
    }

    public void updateSearchItem(String filtered) {
        ItemStack searchItemStack = UIUtil.getSkullByString(SkullData.SEARCH);
        ItemMeta searchItemMeta = Objects.requireNonNull(searchItemStack.getItemMeta());
        searchItemMeta.setDisplayName(ChatColor.GREEN + "Search");
        List<String> searchLore = new ArrayList<>(6);
        searchLore.add(ChatColor.GRAY + "Search Items");
        searchLore.add("");
        searchLore.add(ChatColor.GRAY + "Filtered: " + filtered);
        searchLore.add("");
        searchLore.add(ChatColor.AQUA + "Right click to clear");
        searchLore.add(ChatColor.YELLOW + "Click to edit filter");
        searchItemMeta.setLore(searchLore);
        searchItemStack.setItemMeta(searchItemMeta);
        inventory.setItem(SEARCH_INDEX, searchItemStack);
    }

    public void updateCurrentSearchUIItems() {
        openPage(currentPage);
    }
}
