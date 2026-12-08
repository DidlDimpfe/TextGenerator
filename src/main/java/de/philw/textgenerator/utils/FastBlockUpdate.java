package de.philw.textgenerator.utils;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BiConsumer;

/**
 * Leak-free, time-budgeted, non-physics block placement queue.
 * Uses a single self-cancelling BukkitRunnable and O(1) deque polling so server TPS stays smooth
 * even for very large texts.
 */
public class FastBlockUpdate {

    public static final int DEFAULT_MAX_BLOCKS_PER_TICK = 4000;
    public static final long DEFAULT_MAX_TICK_NANOS = 6_000_000L; // 6 ms per tick budget
    public static final BlockData AIR_DATA = Material.AIR.createBlockData();

    private final JavaPlugin plugin;
    private final World world;
    private final int maxBlocksPerTick;
    private final long maxTickNanos;
    private final Deque<BlockChange> queue = new ArrayDeque<>();

    private BiConsumer<Long, BlockData> onBlockApplied;
    private Runnable onComplete;
    private BukkitRunnable activeTask;
    private boolean cancelled;
    private boolean complete;

    public FastBlockUpdate(JavaPlugin plugin, World world, int maxBlocksPerTick, long maxTickNanos) {
        this.plugin = plugin;
        this.world = world;
        this.maxBlocksPerTick = Math.max(1, maxBlocksPerTick);
        this.maxTickNanos = Math.max(500_000L, maxTickNanos);
    }

    public FastBlockUpdate(JavaPlugin plugin, World world) {
        this(plugin, world, DEFAULT_MAX_BLOCKS_PER_TICK, DEFAULT_MAX_TICK_NANOS);
    }

    public void addBlock(long packedPos, BlockData blockData) {
        queue.addLast(new BlockChange(packedPos, blockData));
    }

    public int size() {
        return queue.size();
    }

    public boolean isEmpty() {
        return queue.isEmpty();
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
        if (queue.isEmpty()) {
            complete = true;
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }

        // Apply first slice immediately on the current tick for snappy small/medium previews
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
        while (!queue.isEmpty()) {
            applyChange(queue.pollFirst());
        }
        complete = true;
        if (onComplete != null) {
            onComplete.run();
        }
    }

    private void processBatch() {
        long deadline = System.nanoTime() + maxTickNanos;
        int processed = 0;

        while (!queue.isEmpty() && processed < maxBlocksPerTick) {
            if (cancelled) {
                return;
            }
            applyChange(queue.pollFirst());
            processed++;
            // Check wall-clock budget periodically to minimize nanoTime overhead
            if ((processed & 63) == 0 && System.nanoTime() >= deadline) {
                break;
            }
        }

        if (queue.isEmpty()) {
            complete = true;
            if (onComplete != null) {
                onComplete.run();
            }
        }
    }

    private void applyChange(BlockChange change) {
        if (change == null || world == null) {
            return;
        }
        int y = BlockPos.unpackY(change.packedPos);
        if (!CompatUtil.isWithinWorldHeight(world, y)) {
            return;
        }
        // applyPhysics = false skips cascading neighbor physics updates (5-10x faster, keeps stairs intact)
        world.getBlockAt(
                BlockPos.unpackX(change.packedPos),
                y,
                BlockPos.unpackZ(change.packedPos)
        ).setBlockData(change.blockData, false);

        if (onBlockApplied != null) {
            onBlockApplied.accept(change.packedPos, change.blockData);
        }
    }

    public boolean isRunning() {
        return !complete && !cancelled && activeTask != null;
    }

    public boolean isComplete() {
        return complete;
    }

    public void cancel() {
        cancelled = true;
        queue.clear();
        if (activeTask != null) {
            activeTask.cancel();
            activeTask = null;
        }
    }

    private record BlockChange(long packedPos, BlockData blockData) {
    }
}
