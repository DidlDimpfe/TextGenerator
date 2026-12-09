package de.philw.textgenerator.utils;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Compact 64-bit packing for Minecraft block coordinates (same bit layout as vanilla BlockPos:
 * 26 bits X, 26 bits Z, 12 bits Y). Zero heap allocations for coordinate lookups.
 */
public final class BlockPos {

    private static final int NUM_X_BITS = 26;
    private static final int NUM_Z_BITS = 26;
    private static final int NUM_Y_BITS = 12;

    private static final long X_MASK = (1L << NUM_X_BITS) - 1L;
    private static final long Z_MASK = (1L << NUM_Z_BITS) - 1L;
    private static final long Y_MASK = (1L << NUM_Y_BITS) - 1L;

    private static final int Z_SHIFT = NUM_Y_BITS;
    private static final int X_SHIFT = NUM_Y_BITS + NUM_Z_BITS;

    private BlockPos() {
    }

    public static long pack(int x, int y, int z) {
        return (((long) x & X_MASK) << X_SHIFT)
                | (((long) z & Z_MASK) << Z_SHIFT)
                | ((long) y & Y_MASK);
    }

    public static long pack(Location location) {
        return pack(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public static long pack(Block block) {
        return pack(block.getX(), block.getY(), block.getZ());
    }

    public static int unpackX(long packed) {
        return (int) (packed >> X_SHIFT);
    }

    public static int unpackY(long packed) {
        return (int) ((packed << (64 - NUM_Y_BITS)) >> (64 - NUM_Y_BITS));
    }

    public static int unpackZ(long packed) {
        return (int) ((packed << NUM_X_BITS) >> (NUM_X_BITS + Z_SHIFT));
    }

    public static Block getBlock(World world, long packed) {
        return world.getBlockAt(unpackX(packed), unpackY(packed), unpackZ(packed));
    }

    public static Location toLocation(World world, long packed) {
        return new Location(world, unpackX(packed), unpackY(packed), unpackZ(packed));
    }
}
