package de.philw.textgenerator.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class NoMoveWhileGenerateListener implements Listener {

    private static final Set<UUID> disallowedToMove = new HashSet<>();

    public static void add(UUID uuid) {
        disallowedToMove.add(uuid);
    }

    public static void remove(UUID uuid) {
        disallowedToMove.remove(uuid);
    }

    public static void clearAll() {
        disallowedToMove.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent e) {
        if (disallowedToMove.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
        }
    }
}
