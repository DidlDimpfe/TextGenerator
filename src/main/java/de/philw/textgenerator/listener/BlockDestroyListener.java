package de.philw.textgenerator.listener;

import de.philw.textgenerator.manager.MessagesManager;
import de.philw.textgenerator.utils.ActiveBlocksTracker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;

public class BlockDestroyListener implements Listener {

    @EventHandler(ignoreCancelled = true)
    public void onBlockDestroy(BlockBreakEvent e) {
        if (ActiveBlocksTracker.isPreviewBlock(e.getBlock())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(MessagesManager.getMessage("blockBreakFromCurrentEditedTextDisabled"));
        }
    }
}
