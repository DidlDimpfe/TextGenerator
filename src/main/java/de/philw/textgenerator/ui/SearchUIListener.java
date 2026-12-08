package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.MessagesManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.Block;
import de.philw.textgenerator.utils.FileUtil;
import de.philw.textgenerator.utils.UIUtil;
import net.wesjd.anvilgui.AnvilGUI;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

public class SearchUIListener implements Listener {

    private final Map<UUID, SearchUI> searchUISToListenTo = new HashMap<>();
    private final Set<UUID> keepOpenOnClose = new HashSet<>();
    // Fallback map when AnvilGUI is unavailable on a brand-new Minecraft release
    private final Map<UUID, SearchUI> pendingChatSearch = new ConcurrentHashMap<>();

    public void cleanupPlayer(UUID uuid) {
        searchUISToListenTo.remove(uuid);
        keepOpenOnClose.remove(uuid);
        pendingChatSearch.remove(uuid);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        SearchUI active = searchUISToListenTo.get(player.getUniqueId());
        if (active != null && e.getView().getTitle().equals(active.inventoryDisplay)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        SearchUI clickedSearchUI = searchUISToListenTo.get(player.getUniqueId());
        if (clickedSearchUI == null) return;
        if (!e.getView().getTitle().equals(clickedSearchUI.inventoryDisplay)) return;
        e.setCancelled(true);
        if (e.getCurrentItem() == null) return;

        switch (e.getRawSlot()) {
            case SearchUI.RETURN_ARROW_INDEX -> {
                searchUISToListenTo.remove(player.getUniqueId());
                new SettingsUI(player);
            }
            case SearchUI.PREVIOUS_PAGE_INDEX -> {
                if (e.getClick().isLeftClick()) {
                    clickedSearchUI.openPage(clickedSearchUI.currentPage - 1);
                } else if (e.getClick().isRightClick()) {
                    clickedSearchUI.openPage(1);
                }
            }
            case SearchUI.NEXT_PAGE_INDEX -> {
                if (e.getClick().isLeftClick()) {
                    clickedSearchUI.openPage(clickedSearchUI.currentPage + 1);
                } else if (e.getClick().isRightClick()) {
                    clickedSearchUI.openPage(UIUtil.getMaxPage(clickedSearchUI.searchedItems, SearchUI.SPACES));
                }
            }
            case SearchUI.SEARCH_INDEX -> {
                if (e.getClick().isRightClick()) {
                    // Right click only clears the filter without closing the inventory
                    clickedSearchUI.search("");
                } else if (e.getClick().isLeftClick()) {
                    openSearchPrompt(player, clickedSearchUI);
                }
            }
            default -> {
                if (e.getRawSlot() < 0 || e.getRawSlot() >= SearchUI.RETURN_ARROW_INDEX) return;
                ItemStack clickedItem = clickedSearchUI.inventory.getItem(e.getRawSlot());
                if (clickedItem == null) return;
                ItemMeta meta = clickedItem.getItemMeta();
                if (meta == null) return;
                String rawData = meta.getPersistentDataContainer().get(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING);
                if (rawData == null) return;

                String[] information = rawData.split(";", 2);
                if (information.length < 2) return;

                switch (Integer.parseInt(information[0])) {
                    case SearchUI.BLOCK_SEARCH_UI -> blockSearchUIValueClicked(player, information);
                    case SearchUI.FONT_SIZE_SEARCH_UI -> fontSizeSearchUIValueClicked(player, information);
                    case SearchUI.LINE_SPACING_SEARCH_UI -> lineSpacingSearchUIValueClicked(player, information);
                    case SearchUI.PLACEMENT_RANGE_SEARCH_UI -> placementRangeSearchUIValueClicked(player, information);
                    case SearchUI.FONT_STYLE_SEARCH_UI -> fontStyleSearchUIValueClicked(player, information);
                    case SearchUI.FONT_SEARCH_UI -> fontSearchUIValueClicked(player, information);
                    default -> {
                    }
                }
            }
        }
    }

    private void openSearchPrompt(Player player, SearchUI clickedSearchUI) {
        UUID uuid = player.getUniqueId();
        keepOpenOnClose.add(uuid);
        AtomicBoolean completed = new AtomicBoolean(false);
        try {
            new AnvilGUI.Builder()
                    .onClick((slot, stateSnapshot) -> {
                        if (slot != AnvilGUI.Slot.OUTPUT) {
                            return Collections.emptyList();
                        }
                        clickedSearchUI.search(stateSnapshot.getText());
                        completed.set(true);
                        return Collections.singletonList(AnvilGUI.ResponseAction.openInventory(clickedSearchUI.inventory));
                    })
                    .onClose(stateSnapshot -> {
                        if (!completed.get()) {
                            searchUISToListenTo.remove(uuid);
                        }
                    })
                    .title(clickedSearchUI.searchDisplayTitle)
                    .itemLeft(new ItemStack(Material.NAME_TAG))
                    .text(" ")
                    .plugin(TextGenerator.getInstance())
                    .open(player);
        } catch (Throwable t) {
            // Graceful fallback to chat input if a future Minecraft version breaks AnvilGUI
            TextGenerator.getInstance().getLogger().log(Level.WARNING,
                    "AnvilGUI unavailable on this server version, falling back to chat search input.", t);
            pendingChatSearch.put(uuid, clickedSearchUI);
            player.closeInventory();
            player.sendMessage(MessagesManager.getMessage("searchChatPrompt"));
        }
    }

    @EventHandler
    public void onChatSearch(AsyncPlayerChatEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        SearchUI targetUI = pendingChatSearch.remove(uuid);
        if (targetUI == null) {
            return;
        }
        e.setCancelled(true);
        String query = e.getMessage().trim();
        Player player = e.getPlayer();
        Bukkit.getScheduler().runTask(TextGenerator.getInstance(), () -> {
            if (!player.isOnline()) {
                searchUISToListenTo.remove(uuid);
                return;
            }
            if (query.equalsIgnoreCase("cancel")) {
                searchUISToListenTo.remove(uuid);
                player.sendMessage(MessagesManager.getMessage("searchChatCancelled"));
                return;
            }
            searchUISToListenTo.put(uuid, targetUI);
            targetUI.search(query);
            player.openInventory(targetUI.inventory);
        });
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player player)) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (keepOpenOnClose.remove(uuid)) {
            return;
        }
        SearchUI active = searchUISToListenTo.get(uuid);
        if (active != null && e.getView().getTitle().equals(active.inventoryDisplay)) {
            searchUISToListenTo.remove(uuid);
        }
    }

    public void addSearchUI(UUID uuid, SearchUI searchUI) {
        searchUISToListenTo.put(uuid, searchUI);
    }

    public Map<UUID, SearchUI> getSearchUISToListenTo() {
        return searchUISToListenTo;
    }

    private void refreshPlayerSearchUI(UUID uuid, Class<? extends SearchUI> uiClass) {
        SearchUI ui = searchUISToListenTo.get(uuid);
        if (uiClass.isInstance(ui)) {
            ui.updateCurrentSearchUIItems();
        }
    }

    private void blockSearchUIValueClicked(Player player, String[] information) {
        Block block = Block.fromName(information[1]);
        if (block == null) return;
        UUID uuid = player.getUniqueId();
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        if (currentEditedText == null) {
            PlayerSettingsManager.setBlock(uuid, block);
            refreshPlayerSearchUI(uuid, BlockSearchUI.class);
        } else {
            if (block.equals(currentEditedText.getTextInstance().getBlock())) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseValueAlreadySelected", "block", block.getDisplay()));
            } else if (!currentEditedText.setBlock(block)) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseBlockHasNoSlabOrStairAndSpecificFontSizeIsSelected",
                        block.getDisplay()));
            } else {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.success", "block", block.getDisplay()));
            }
            player.closeInventory();
        }
    }

    private void fontSizeSearchUIValueClicked(Player player, String[] information) {
        int fontSize = Integer.parseInt(information[1]);
        UUID uuid = player.getUniqueId();
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        if (currentEditedText == null) {
            PlayerSettingsManager.setFontSize(uuid, fontSize);
            refreshPlayerSearchUI(uuid, FontSizeSearchUI.class);
        } else {
            if (fontSize == currentEditedText.getTextInstance().getFontSize()) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseValueAlreadySelected", "font size", fontSize));
            } else {
                int changeValid = currentEditedText.setFontSize(fontSize);
                if (changeValid == CurrentEditedText.VALID) {
                    player.sendMessage(MessagesManager.getMessage(
                            "changedValueOfCurrentText.success", "font size", fontSize));
                    if (currentEditedText.getTextInstance().getFontSize() < 9) {
                        player.sendMessage(MessagesManager.getMessage("changedValueOfCurrentText.specificFontSizeInfo"));
                    }
                } else if (changeValid == CurrentEditedText.BLOCK_HAS_NO_SLAB_OR_STAIR) {
                    player.sendMessage(MessagesManager.getMessage(
                            "changedValueOfCurrentText.deniedBecauseBlockHasNoSlabOrStairAndSpecificFontSizeIsSelected",
                            currentEditedText.getTextInstance().getBlock().getDisplay()));
                } else if (changeValid == CurrentEditedText.TEXT_IS_NOT_VALID_FOR_SPECIFIC_FONT_SIZE) {
                    player.sendMessage(MessagesManager.getMessage(
                            "changedValueOfCurrentText.deniedBecauseSpecificFontSizeIsSelectedButTextIsNotValid",
                            currentEditedText.getTextInstance().getText()));
                }
            }
            player.closeInventory();
        }
    }

    private void lineSpacingSearchUIValueClicked(Player player, String[] information) {
        int lineSpacing = Integer.parseInt(information[1]);
        UUID uuid = player.getUniqueId();
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        if (currentEditedText == null) {
            PlayerSettingsManager.setLineSpacing(uuid, lineSpacing);
            refreshPlayerSearchUI(uuid, LineSpacingSearchUI.class);
        } else {
            if (lineSpacing == currentEditedText.getTextInstance().getLineSpacing()) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseValueAlreadySelected", "line spacing", lineSpacing));
            } else {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.success", "line spacing", lineSpacing));
                currentEditedText.setLineSpacing(lineSpacing);
            }
            player.closeInventory();
        }
    }

    private void placementRangeSearchUIValueClicked(Player player, String[] information) {
        int placementRange = Integer.parseInt(information[1]);
        UUID uuid = player.getUniqueId();
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        if (currentEditedText == null) {
            PlayerSettingsManager.setPlacementRange(uuid, placementRange);
            refreshPlayerSearchUI(uuid, PlacementRangeSearchUI.class);
        } else {
            if (placementRange == currentEditedText.getTextInstance().getPlacementRange()) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseValueAlreadySelected", "placement range", placementRange));
            } else {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.success", "placement range", placementRange));
                currentEditedText.setPlacementRange(placementRange);
            }
            player.closeInventory();
        }
    }

    private void fontStyleSearchUIValueClicked(Player player, String[] information) {
        String fontStyle = information[1];
        int fontStyleAsNumber = FileUtil.fromFontStyleStringToInt(fontStyle);
        UUID uuid = player.getUniqueId();
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        if (currentEditedText == null) {
            PlayerSettingsManager.setFontStyle(uuid, fontStyle);
            refreshPlayerSearchUI(uuid, FontStyleSearchUI.class);
        } else {
            if (fontStyleAsNumber == currentEditedText.getTextInstance().getFontStyle()) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseValueAlreadySelected", "font style", fontStyle));
            } else if (currentEditedText.setFontStyle(fontStyleAsNumber)) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.success", "font style", fontStyle));
            } else {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseItWouldNotMakeADifference", "font style", fontStyle));
            }
            player.closeInventory();
        }
    }

    private void fontSearchUIValueClicked(Player player, String[] information) {
        String fontName = information[1];
        UUID uuid = player.getUniqueId();
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        if (currentEditedText == null) {
            PlayerSettingsManager.setFontName(uuid, fontName);
            refreshPlayerSearchUI(uuid, FontSearchUI.class);
        } else {
            if (Objects.equals(fontName, currentEditedText.getTextInstance().getFontName())) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseValueAlreadySelected", "font", fontName));
            } else if (currentEditedText.setFont(fontName)) {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.success", "font", fontName));
            } else {
                player.sendMessage(MessagesManager.getMessage(
                        "changedValueOfCurrentText.deniedBecauseItWouldNotMakeADifference", "font", fontName));
            }
            player.closeInventory();
        }
    }
}
