package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.MessagesManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public class SettingsUIListener implements Listener {

    private boolean isSettingsTitle(String title) {
        return SettingsUI.SETTINGS_TITLE.equals(title) || SettingsUI.EDIT_MENU_TITLE.equals(title);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        if (isSettingsTitle(e.getView().getTitle())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!isSettingsTitle(e.getView().getTitle())) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (e.getCurrentItem() == null) {
            return;
        }
        switch (e.getRawSlot()) {
            case SettingsUI.FONT_SIZE_INDEX -> new FontSizeSearchUI(player);
            case SettingsUI.LINE_SPACING_INDEX -> new LineSpacingSearchUI(player);
            case SettingsUI.BLOCKS_INDEX -> new BlockSearchUI(player);
            case SettingsUI.DRAG_TO_MOVE_INDEX -> toggleDragToMove(player);
            case SettingsUI.PLACE_RANGE_INDEX -> placeRangeIndexClicked(player);
            case SettingsUI.FONT_STYLE_INDEX -> new FontStyleSearchUI(player);
            case SettingsUI.UNDERLINE_INDEX -> toggleUnderline(player);
            case SettingsUI.FONT_INDEX -> new FontSearchUI(player);
            default -> {
            }
        }
    }

    private void toggleDragToMove(Player player) {
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(player.getUniqueId());
        if (currentEditedText == null) {
            boolean dragToMove = !PlayerSettingsManager.isDragToMove(player.getUniqueId());
            PlayerSettingsManager.setDragToMove(player.getUniqueId(), dragToMove);
            new SettingsUI(player);
        } else {
            boolean dragToMove = !currentEditedText.getTextInstance().isDragToMove();
            currentEditedText.setDragToMoveTasks(dragToMove);
            player.sendMessage(MessagesManager.getMessage("changedValueOfCurrentText.success", "drag to move",
                    dragToMove));
            player.closeInventory();
        }
    }

    private void placeRangeIndexClicked(Player player) {
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(player.getUniqueId());
        if (currentEditedText == null) {
            new PlacementRangeSearchUI(player);
        } else if (currentEditedText.getTextInstance().isDragToMove()) {
            new PlacementRangeSearchUI(player);
        } else {
            player.sendMessage(MessagesManager.getMessage("placementRangeIndexUIDenied"));
            player.closeInventory();
        }
    }

    private void toggleUnderline(Player player) {
        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(player.getUniqueId());
        if (currentEditedText == null) {
            boolean underline = !PlayerSettingsManager.isUnderline(player.getUniqueId());
            PlayerSettingsManager.setUnderline(player.getUniqueId(), underline);
            new SettingsUI(player);
        } else {
            boolean underline = !currentEditedText.getTextInstance().isUnderline();
            currentEditedText.setUnderline(underline);
            player.sendMessage(MessagesManager.getMessage("changedValueOfCurrentText.success", "underline",
                    underline));
            player.closeInventory();
        }
    }
}
