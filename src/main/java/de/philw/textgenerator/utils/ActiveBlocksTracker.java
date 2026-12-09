package de.philw.textgenerator.utils;

import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * O(1) tracker for all blocks currently part of an active text preview.
 * Replaces Bukkit block MetadataValue storage (which leaks/churns CraftMetaDataStore strings)
 * and prevents players' previews from colliding with each other.
 */
public final class ActiveBlocksTracker {

    private static final Map<UUID, Map<Long, UUID>> WORLD_BLOCKS = new HashMap<>();

    private ActiveBlocksTracker() {
    }

    public static void claim(World world, long packedPos, UUID ownerUuid) {
        if (world == null || ownerUuid == null) {
            return;
        }
        WORLD_BLOCKS.computeIfAbsent(world.getUID(), k -> new HashMap<>()).put(packedPos, ownerUuid);
    }

    public static void release(World world, long packedPos, UUID ownerUuid) {
        if (world == null) {
            return;
        }
        Map<Long, UUID> map = WORLD_BLOCKS.get(world.getUID());
        if (map == null) {
            return;
        }
        UUID currentOwner = map.get(packedPos);
        if (currentOwner != null && currentOwner.equals(ownerUuid)) {
            map.remove(packedPos);
            if (map.isEmpty()) {
                WORLD_BLOCKS.remove(world.getUID());
            }
        }
    }

    public static void releaseAll(World world, Iterable<Long> positions, UUID ownerUuid) {
        if (world == null) {
            return;
        }
        Map<Long, UUID> map = WORLD_BLOCKS.get(world.getUID());
        if (map == null) {
            return;
        }
        for (long pos : positions) {
            UUID currentOwner = map.get(pos);
            if (currentOwner != null && currentOwner.equals(ownerUuid)) {
                map.remove(pos);
            }
        }
        if (map.isEmpty()) {
            WORLD_BLOCKS.remove(world.getUID());
        }
    }

    public static boolean isPreviewBlock(Block block) {
        if (block == null) {
            return false;
        }
        Map<Long, UUID> map = WORLD_BLOCKS.get(block.getWorld().getUID());
        return map != null && map.containsKey(BlockPos.pack(block));
    }

    public static boolean isOwnedBy(World world, long packedPos, UUID ownerUuid) {
        if (world == null || ownerUuid == null) {
            return false;
        }
        Map<Long, UUID> map = WORLD_BLOCKS.get(world.getUID());
        if (map == null) {
            return false;
        }
        return ownerUuid.equals(map.get(packedPos));
    }

    public static Map<Long, UUID> getWorldMap(World world) {
        if (world == null) {
            return null;
        }
        return WORLD_BLOCKS.get(world.getUID());
    }

    public static void clearAll() {
        WORLD_BLOCKS.clear();
    }
}
