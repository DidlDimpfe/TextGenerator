package de.philw.textgenerator.utils;

import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Arrays;
import java.util.function.BiConsumer;

/**
 * Zero-allocation, chunk-cached, time-budgeted, non-physics block placement queue.
 * Stores pending block updates in primitive parallel arrays (no per-block wrapper objects),
 * caches the current Chunk across adjacent writes, and runs in a single self-cancelling tick loop.
 */
public class FastBlockUpdate {

    public static final int DEFAULT_MAX_BLOCKS_PER_TICK = 4000;
    public static final long DEFAULT_MAX_TICK_NANOS = 6_000_000L; // 6 ms per tick budget
    public static final BlockData AIR_DATA = Material.AIR.createBlockData();

    private final JavaPlugin plugin;
    private final World world;
    private final int maxBlocksPerTick;
    private final long maxTickNanos;
    private final int worldMinY;
    private final int worldMaxY;

    private long[] positions;
    private BlockData[] blockDatas;
    private int head;
    private int tail;

    private BiConsumer<Long, BlockData> onBlockApplied;
    private Runnable onComplete;
    private BukkitRunnable activeTask;
    private boolean cancelled;
    private boolean complete;

    public FastBlockUpdate(JavaPlugin plugin, World world, int maxBlocksPerTick, long maxTickNanos, int initialCapacity) {
        this.plugin = plugin;
        this.world = world;
        this.maxBlocksPerTick = Math.max(1, maxBlocksPerTick);
        this.maxTickNanos = Math.max(500_000L, maxTickNanos);
        this.worldMinY = world != null ? world.getMinHeight() : -64;
        this.worldMaxY = world != null ? world.getMaxHeight() : 320;
        int cap = Math.max(16, initialCapacity);
        this.positions = new long[cap];
        this.blockDatas = new BlockData[cap];
    }

    public FastBlockUpdate(JavaPlugin plugin, World world, int maxBlocksPerTick, long maxTickNanos) {
        this(plugin, world, maxBlocksPerTick, maxTickNanos, 256);
    }

    public FastBlockUpdate(JavaPlugin plugin, World world) {
        this(plugin, world, DEFAULT_MAX_BLOCKS_PER_TICK, DEFAULT_MAX_TICK_NANOS, 256);
    }

    public void addBlock(long packedPos, BlockData blockData) {
        if (tail == positions.length) {
            int newCap = positions.length + (positions.length >> 1) + 16;
            positions = Arrays.copyOf(positions, newCap);
            blockDatas = Arrays.copyOf(blockDatas, newCap);
        }
        positions[tail] = packedPos;
        blockDatas[tail] = blockData;
        tail++;
    }

    public int size() {
        return tail - head;
    }

    public boolean isEmpty() {
        return head >= tail;
    }

    public void setOnBlockApplied(BiConsumer<Long, BlockData> onBlockApplied) {
        this.onBlockApplied = onBlockApplied;
    }

    public void setOnComplete(Runnable onComplete) {
        this.onComplete = onComplete;
    }

    public void run() {
        if (cancelled || complete) {
            return;
        }
        if (isEmpty()) {
            complete = true;
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }

        // Apply first slice immediately on the current tick
        processBatch();
        if (complete || cancelled) {
            return;
        }

        activeTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (cancelled) {
                    cancel();
                    activeTask = null;
                    return;
                }
                processBatch();
                if (complete || cancelled) {
                    cancel();
                    activeTask = null;
                }
            }
        };
        activeTask.runTaskTimer(plugin, 1L, 1L);
    }

    /**
     * Synchronously drains all remaining changes without scheduling tasks (safe during onDisable).
     */
    public void flushImmediately() {
        if (activeTask != null) {
            activeTask.cancel();
            activeTask = null;
        }
        if (cancelled || complete) {
            return;
        }
        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        Chunk cachedChunk = null;

        while (head < tail) {
            long packed = positions[head];
            BlockData data = blockDatas[head];
            blockDatas[head] = null;
            head++;

            cachedChunk = applyChange(packed, data, lastChunkX, lastChunkZ, cachedChunk);
            if (cachedChunk != null) {
                lastChunkX = cachedChunk.getX();
                lastChunkZ = cachedChunk.getZ();
            }
        }
        complete = true;
        if (onComplete != null) {
            onComplete.run();
        }
    }

    private void processBatch() {
        long deadline = System.nanoTime() + maxTickNanos;
        int processed = 0;

        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        Chunk cachedChunk = null;

        while (head < tail && processed < maxBlocksPerTick) {
            if (cancelled) {
                return;
            }
            long packed = positions[head];
            BlockData data = blockDatas[head];
            blockDatas[head] = null;
            head++;

            cachedChunk = applyChange(packed, data, lastChunkX, lastChunkZ, cachedChunk);
            if (cachedChunk != null) {
                lastChunkX = cachedChunk.getX();
                lastChunkZ = cachedChunk.getZ();
            }

            processed++;
            if ((processed & 63) == 0 && System.nanoTime() >= deadline) {
                break;
            }
        }

        if (head >= tail) {
            complete = true;
            if (onComplete != null) {
                onComplete.run();
            }
        }
    }

    private Chunk applyChange(long packedPos, BlockData data, int lastChunkX, int lastChunkZ, Chunk cachedChunk) {
        if (world == null || data == null) {
            return cachedChunk;
        }
        int y = BlockPos.unpackY(packedPos);
        if (y < worldMinY || y >= worldMaxY) {
            return cachedChunk;
        }
        int x = BlockPos.unpackX(packedPos);
        int z = BlockPos.unpackZ(packedPos);

        // Skip redundant air-over-air writes without touching chunk dirty flags
        if (data.getMaterial() == Material.AIR && world.getType(x, y, z) == Material.AIR) {
            if (onBlockApplied != null) {
                onBlockApplied.accept(packedPos, data);
            }
            return cachedChunk;
        }

        int cx = x >> 4;
        int cz = z >> 4;
        if (cachedChunk == null || cx != lastChunkX || cz != lastChunkZ) {
            cachedChunk = world.getChunkAt(cx, cz);
        }

        // Direct chunk-local block write with applyPhysics=false skips world chunk-map lookup & physics cascade
        cachedChunk.getBlock(x & 15, y, z & 15).setBlockData(data, false);

        if (onBlockApplied != null) {
            onBlockApplied.accept(packedPos, data);
        }
        return cachedChunk;
    }

    public boolean isRunning() {
        return !complete && !cancelled && activeTask != null;
    }

    public boolean isComplete() {
        return complete;
    }

    public void cancel() {
        cancelled = true;
        Arrays.fill(blockDatas, head, tail, null);
        head = tail;
        if (activeTask != null) {
            activeTask.cancel();
            activeTask = null;
        }
    }
}
