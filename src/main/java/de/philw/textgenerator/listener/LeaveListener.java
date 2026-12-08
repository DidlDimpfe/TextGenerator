package de.philw.textgenerator.listener;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class LeaveListener implements Listener {

    @EventHandler
    public void onPlayerLeave(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        NoMoveWhileGenerateListener.remove(uuid);
        TextGenerator.getInstance().getSearchUIListener().cleanupPlayer(uuid);

        CurrentEditedText currentEditedText =
                TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().remove(uuid);
        if (currentEditedText != null) {
            currentEditedText.confirm(true);
        }
    }
}
