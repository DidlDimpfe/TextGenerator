package de.philw.textgenerator.font;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.listener.NoMoveWhileGenerateListener;
import de.philw.textgenerator.manager.ConfigManager;
import de.philw.textgenerator.manager.GeneratedTextsManager;
import de.philw.textgenerator.manager.MessagesManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.preview.GreedyMesher;
import de.philw.textgenerator.preview.HybridPreviewRenderer;
import de.philw.textgenerator.preview.TextPreviewRenderer;
import de.philw.textgenerator.utils.ActiveBlocksTracker;
import de.philw.textgenerator.utils.BlockPos;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.Direction;
import de.philw.textgenerator.utils.FastBlockUpdate;
import de.philw.textgenerator.utils.GenerateUtil;
import de.philw.textgenerator.utils.TextInstance;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class CurrentEditedText {

    public static final int BLOCK_HAS_NO_SLAB_OR_STAIR = 0;
    public static final int TEXT_IS_NOT_VALID_FOR_SPECIFIC_FONT_SIZE = 1;
    public static final int VALID = 2;
    public static final int WOULD_OVERRIDE_OTHER_BLOCKS = 3;

    private final Player player;
    private final UUID playerUuid;
    private final World world;
    private final int worldMinY;
    private final int worldMaxY;
    private final List<BukkitTask> dragToMoveTasks = new ArrayList<>();
    private final TextPreviewRenderer previewRenderer;
    private final Set<Long> pendingWorldRemoval = new HashSet<>();

    private TextInstance textInstance;
    private String[][] blocks;
    private List<GreedyMesher.MeshRect> meshRects = Collections.emptyList();
    private List<GreedyMesher.MeshRect> originalActualMeshRects;
    private FastBlockUpdate activeWorldUpdate;
    private int generateSuccess;
    private boolean hasValidPosition;
    private boolean notTheSameAsItWas;
    private boolean closed;
    private int dragTickCounter;
    private Location previousPlayerLocation;

    // Fast-fail collision cache: test the last colliding grid cell first on the next move
    private int lastCollisionRow = -1;
    private int lastCollisionCol = -1;

    public CurrentEditedText(Player player, String wantedText) { // For first Generate
        this.player = player;
        this.playerUuid = player.getUniqueId();
        this.world = player.getWorld();
        this.worldMinY = world.getMinHeight();
        this.worldMaxY = world.getMaxHeight();
        this.previousPlayerLocation = player.getLocation().clone();
        this.previewRenderer = new HybridPreviewRenderer(player, world);

        int placementRange = PlayerSettingsManager.getPlacementRange(playerUuid);
        Location initialMiddle = getMiddleLocationFromPlayersSight(player, placementRange);
        if (initialMiddle == null) {
            initialMiddle = player.getLocation().getBlock().getLocation();
        }

        this.textInstance = TextInstance.getTextInstanceBuilder()
                .withBlock(PlayerSettingsManager.getBlock(playerUuid))
                .withFontSize(PlayerSettingsManager.getFontSize(playerUuid))
                .withFontName(PlayerSettingsManager.getFontName(playerUuid))
                .withFontStyle(PlayerSettingsManager.getFontStyle(playerUuid))
                .withUnderline(PlayerSettingsManager.isUnderline(playerUuid))
                .withLineSpacing(PlayerSettingsManager.getLineSpacing(playerUuid))
                .withMiddleLocation(initialMiddle)
                .withText(wantedText)
                .withDirection(resolveTextDirection(player))
                .withPlacementRange(placementRange)
                .withDragToMove(PlayerSettingsManager.isDragToMove(playerUuid))
                .build();

        if (textInstance.getFontSize() < 9) {
            if (GenerateUtil.isNotTextValidForSpecificFontSize(wantedText)) {
                generateSuccess = TEXT_IS_NOT_VALID_FOR_SPECIFIC_FONT_SIZE;
                return;
            }
            if (!textInstance.getBlock().hasSlabAndStairs()) {
                generateSuccess = BLOCK_HAS_NO_SLAB_OR_STAIR;
                return;
            }
        }

        generateSuccess = VALID;
        updateBlockArray();
        updatePreview(false);
        playSound();
        if (textInstance.isDragToMove()) {
            addDragToMoveTasks();
        }
    }

    public CurrentEditedText(Player player, TextInstance textInstance) { // For Edit
        GeneratedTextsManager.removeTextInstance(textInstance.getUuid());
        this.player = player;
        this.playerUuid = player.getUniqueId();
        this.world = textInstance.getTopLeftLocation().getWorld() != null
                ? textInstance.getTopLeftLocation().getWorld()
                : player.getWorld();
        this.worldMinY = world.getMinHeight();
        this.worldMaxY = world.getMaxHeight();
        this.previousPlayerLocation = player.getLocation().clone();
        this.previewRenderer = new HybridPreviewRenderer(player, world);

        textInstance.setPlacementRange(PlayerSettingsManager.getPlacementRange(playerUuid));
        textInstance.setDragToMove(false);
        this.textInstance = textInstance;

        updateBlockArray();
        this.notTheSameAsItWas = false;

        FastBlockUpdate clearOriginal = new FastBlockUpdate(
                TextGenerator.getInstance(),
                world,
                ConfigManager.getMaxBlocksPerTick(),
                ConfigManager.getMaxTickTimeNanos(),
                Math.max(64, meshRects.size() * 4)
        );

        Location topLeft = textInstance.getTopLeftLocation();
        int topX = topLeft.getBlockX();
        int topY = topLeft.getBlockY();
        int topZ = topLeft.getBlockZ();
        Direction dir = textInstance.getDirection();

        // Track what actually exists in the real world so the hologram mirrors reality until /tg reset
        String[][] actualBlocks = new String[blocks.length][blocks[0].length];

        for (GreedyMesher.MeshRect rect : meshRects) {
            String expected = rect.blockDataString();
            for (int dr = 0; dr < rect.height(); dr++) {
                int r = rect.row() + dr;
                int y = topY - r;
                if (y < worldMinY || y >= worldMaxY) {
                    notTheSameAsItWas = true;
                    continue;
                }
                for (int dc = 0; dc < rect.width(); dc++) {
                    int col = rect.col() + dc;
                    int x = toWorldX(topX, col, dir);
                    int z = toWorldZ(topZ, col, dir);
                    BlockData actualData = world.getBlockData(x, y, z);
                    if (actualData.getMaterial() == Material.AIR) {
                        notTheSameAsItWas = true;
                        continue;
                    }
                    if (!matchesExpectedBlock(actualData, expected)) {
                        notTheSameAsItWas = true;
                        continue;
                    }
                    actualBlocks[r][col] = expected;
                    long packed = BlockPos.pack(x, y, z);
                    pendingWorldRemoval.add(packed);
                    clearOriginal.addBlock(packed, FastBlockUpdate.AIR_DATA);
                }
            }
        }

        if (notTheSameAsItWas) {
            this.blocks = actualBlocks;
            this.meshRects = GreedyMesher.mesh(actualBlocks);
        }
        this.originalActualMeshRects = this.meshRects;

        clearOriginal.setOnBlockApplied((pos, data) -> pendingWorldRemoval.remove(pos));
        clearOriginal.setOnComplete(() -> {
            if (activeWorldUpdate == clearOriginal) {
                activeWorldUpdate = null;
            }
            // Wait 1 tick so Paper flushes the real AIR chunk-section updates to the client BEFORE
            // FakeBlockPreviewRenderer sends client-side blocks (prevents AIR packets wiping the preview)
            Bukkit.getScheduler().runTaskLater(TextGenerator.getInstance(), () -> {
                if (closed || !player.isOnline()) {
                    return;
                }
                updatePreview(false);
                playSound();
            }, 1L);
        });
        activeWorldUpdate = clearOriginal;
        clearOriginal.run();
    }

    private static boolean matchesExpectedBlock(BlockData actualData, String expectedString) {
        BlockData expectedData = GenerateUtil.parseBlockData(expectedString);
        if (expectedData == null) {
            return actualData.getAsString().contains(expectedString);
        }
        if (actualData.getMaterial() != expectedData.getMaterial()) {
            return false;
        }
        if (expectedData instanceof Slab expectedSlab && actualData instanceof Slab actualSlab) {
            return actualSlab.getType() == expectedSlab.getType();
        }
        if (expectedData instanceof Stairs expectedStairs && actualData instanceof Stairs actualStairs) {
            // Compare half + facing, ignoring vanilla's auto-connected corner shape (inner_left/outer_right)
            return actualStairs.getHalf() == expectedStairs.getHalf()
                    && actualStairs.getFacing() == expectedStairs.getFacing();
        }
        return true;
    }

    private static int toWorldX(int topX, int col, Direction dir) {
        return switch (dir) {
            case EAST -> topX + col;
            case WEST -> topX - col;
            case NORTH, SOUTH -> topX;
        };
    }

    private static int toWorldZ(int topZ, int col, Direction dir) {
        return switch (dir) {
            case SOUTH -> topZ + col;
            case NORTH -> topZ - col;
            case EAST, WEST -> topZ;
        };
    }

    private Direction resolveTextDirection(Player player) {
        try {
            return Direction.valueOf(player.getFacing().name()).getRightDirection();
        } catch (IllegalArgumentException ignored) {
            return Direction.EAST;
        }
    }

    private void addDragToMoveTasks() {
        stopDragToMoveTasks();
        // 1-tick cadence (20 Hz) paired with 1-tick translation interpolation for immediate, fluid response
        dragToMoveTasks.add(Bukkit.getScheduler().runTaskTimer(TextGenerator.getInstance(), () -> {
            if (closed || !player.isOnline() || !player.getWorld().equals(world)) {
                return;
            }
            dragTickCounter++;
            // For massive texts using fake-block fallback (> maxHologramEntities), update smoothly at 10 Hz
            // instead of freezing while the mouse moves
            if (de.philw.textgenerator.preview.BlockDisplayPreviewRenderer.countCells(meshRects) > ConfigManager.getMaxHologramEntities()
                    && (dragTickCounter & 1) != 0) {
                return;
            }

            Location currentLoc = player.getLocation();
            boolean sameWorld = previousPlayerLocation != null
                    && currentLoc.getWorld() != null
                    && currentLoc.getWorld().equals(previousPlayerLocation.getWorld());

            // Skip work only when the player truly stood completely still
            if (sameWorld
                    && currentLoc.getX() == previousPlayerLocation.getX()
                    && currentLoc.getY() == previousPlayerLocation.getY()
                    && currentLoc.getZ() == previousPlayerLocation.getZ()
                    && currentLoc.getYaw() == previousPlayerLocation.getYaw()
                    && currentLoc.getPitch() == previousPlayerLocation.getPitch()) {
                return;
            }

            previousPlayerLocation = currentLoc.clone();
            refreshBlocksByPlayersSight();
        }, 1L, 1L));
    }

    private void stopDragToMoveTasks() {
        for (BukkitTask bukkitTask : dragToMoveTasks) {
            bukkitTask.cancel();
        }
        dragToMoveTasks.clear();
    }

    public void save() {
        save(false);
    }

    public void save(boolean sync) {
        textInstance.setBottomRightLocation(GenerateUtil.editLocation(textInstance, textInstance.getTopLeftLocation(),
                blocks[0].length - 1, blocks.length - 1, 0, 0, 0, 0));
        GeneratedTextsManager.saveTextInstance(textInstance, sync);
    }

    public void refreshBlocksByPlayersSight() {
        if (!player.getWorld().equals(world)) {
            return;
        }
        Location newMiddleLocation = getMiddleLocationFromPlayersSight(player, textInstance.getPlacementRange());
        if (newMiddleLocation == null) {
            return;
        }
        Direction playerWantsDirection = resolveTextDirection(player);
        boolean directionChanged = textInstance.getDirection() != playerWantsDirection;
        if (!directionChanged && GenerateUtil.areLocationsEqual(newMiddleLocation, textInstance.getMiddleLocation())) {
            return;
        }
        if (directionChanged) {
            textInstance.setDirection(playerWantsDirection);
            if (textInstance.getFontSize() < 9) {
                updateBlockArray();
            }
        }
        textInstance.setMiddleLocation(newMiddleLocation);
        updatePreview(true);
    }

    private void updatePreview(boolean sendCollisionMessage) {
        updateTopLeftLocation();
        boolean wasValid = hasValidPosition;
        hasValidPosition = checkSpaceAtCurrentLocation();

        previewRenderer.update(
                textInstance.getTopLeftLocation(),
                textInstance.getDirection(),
                blocks,
                meshRects,
                hasValidPosition
        );

        if (!hasValidPosition) {
            if (!sendCollisionMessage) {
                generateSuccess = WOULD_OVERRIDE_OTHER_BLOCKS;
            } else if (wasValid) {
                player.sendMessage(MessagesManager.getMessage("textCannotBeBuildBecauseItWouldOverrideOtherBlocks"));
            }
        }
    }

    /**
     * Zero-CraftBlock-allocation collision check:
     * 1) O(1) vertical world-bounds check.
     * 2) O(1) last-collision hint fast-fail when dragging across obstacles.
     * 3) Iterates only non-null greedy mesh rectangles using world.getType(x, y, z).
     */
    private boolean checkSpaceAtCurrentLocation() {
        Location topLeft = textInstance.getTopLeftLocation();
        if (topLeft == null || blocks == null || blocks.length == 0 || blocks[0].length == 0) {
            return false;
        }
        int topX = topLeft.getBlockX();
        int topY = topLeft.getBlockY();
        int topZ = topLeft.getBlockZ();

        // If the edited text has no blocks left in the world (all broken), it cannot collide
        if (meshRects.isEmpty()) {
            return true;
        }

        // Fast O(1) world-height bounding check for the entire text
        if (topY >= worldMaxY || (topY - blocks.length + 1) < worldMinY) {
            return false;
        }

        Direction dir = textInstance.getDirection();
        Map<Long, UUID> worldActive = ActiveBlocksTracker.getWorldMap(world);
        boolean hasActiveOthers = worldActive != null && !worldActive.isEmpty();
        boolean hasPendingRemovals = !pendingWorldRemoval.isEmpty();

        // Fast-fail hint: re-check the previously colliding cell first (O(1) fail while dragging over walls)
        if (lastCollisionRow >= 0 && lastCollisionRow < blocks.length
                && lastCollisionCol >= 0 && lastCollisionCol < blocks[0].length
                && blocks[lastCollisionRow][lastCollisionCol] != null) {
            int hx = toWorldX(topX, lastCollisionCol, dir);
            int hy = topY - lastCollisionRow;
            int hz = toWorldZ(topZ, lastCollisionCol, dir);
            if (isCellBlocked(hx, hy, hz, hasPendingRemovals, hasActiveOthers, worldActive)) {
                return false;
            }
        }

        // Iterate only occupied mesh rectangles (skips ~65% empty null cells)
        for (GreedyMesher.MeshRect rect : meshRects) {
            int baseRow = rect.row();
            int baseCol = rect.col();
            int rectH = rect.height();
            int rectW = rect.width();
            for (int dr = 0; dr < rectH; dr++) {
                int r = baseRow + dr;
                int y = topY - r;
                for (int dc = 0; dc < rectW; dc++) {
                    int c = baseCol + dc;
                    int x = toWorldX(topX, c, dir);
                    int z = toWorldZ(topZ, c, dir);
                    if (isCellBlocked(x, y, z, hasPendingRemovals, hasActiveOthers, worldActive)) {
                        lastCollisionRow = r;
                        lastCollisionCol = c;
                        return false;
                    }
                }
            }
        }

        lastCollisionRow = -1;
        lastCollisionCol = -1;
        return true;
    }

    private boolean isCellBlocked(int x, int y, int z,
                                  boolean hasPendingRemovals,
                                  boolean hasActiveOthers,
                                  Map<Long, UUID> worldActive) {
        if (hasPendingRemovals && pendingWorldRemoval.contains(BlockPos.pack(x, y, z))) {
            return false;
        }
        // RegionAccessor#getType(x, y, z) avoids allocating a CraftBlock object per check
        if (world.getType(x, y, z) != Material.AIR) {
            return true;
        }
        if (hasActiveOthers) {
            UUID owner = worldActive.get(BlockPos.pack(x, y, z));
            return owner != null && !owner.equals(playerUuid);
        }
        return false;
    }

    private void materializeIntoWorld(TextInstance instance, List<GreedyMesher.MeshRect> rects,
                                      boolean sync, Runnable onComplete) {
        if (activeWorldUpdate != null) {
            if (sync) {
                activeWorldUpdate.flushImmediately();
            } else {
                activeWorldUpdate.cancel();
            }
            activeWorldUpdate = null;
        }
        pendingWorldRemoval.clear();

        Location topLeft = instance.getTopLeftLocation();
        if (topLeft == null || rects == null || rects.isEmpty()) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }

        int estimatedBlocks = 0;
        for (GreedyMesher.MeshRect rect : rects) {
            estimatedBlocks += rect.width() * rect.height();
        }

        FastBlockUpdate builder = new FastBlockUpdate(
                TextGenerator.getInstance(),
                world,
                ConfigManager.getMaxBlocksPerTick(),
                ConfigManager.getMaxTickTimeNanos(),
                estimatedBlocks
        );

        int topX = topLeft.getBlockX();
        int topY = topLeft.getBlockY();
        int topZ = topLeft.getBlockZ();
        Direction dir = instance.getDirection();

        long[] trackedPositions = new long[estimatedBlocks];
        int trackedCount = 0;

        for (GreedyMesher.MeshRect rect : rects) {
            BlockData blockData = GenerateUtil.parseBlockData(rect.blockDataString());
            if (blockData == null) {
                continue;
            }
            int baseRow = rect.row();
            int baseCol = rect.col();
            for (int dc = 0; dc < rect.width(); dc++) {
                // Column-major order keeps all vertical blocks in the exact same (chunkX, chunkZ)
                int col = baseCol + dc;
                int x = toWorldX(topX, col, dir);
                int z = toWorldZ(topZ, col, dir);
                for (int dr = 0; dr < rect.height(); dr++) {
                    int y = topY - (baseRow + dr);
                    if (y < worldMinY || y >= worldMaxY) {
                        continue;
                    }
                    long pos = BlockPos.pack(x, y, z);
                    ActiveBlocksTracker.claim(world, pos, playerUuid);
                    builder.addBlock(pos, blockData);
                    trackedPositions[trackedCount++] = pos;
                }
            }
        }

        final int finalTrackedCount = trackedCount;
        builder.setOnComplete(() -> {
            for (int i = 0; i < finalTrackedCount; i++) {
                ActiveBlocksTracker.release(world, trackedPositions[i], playerUuid);
            }
            if (activeWorldUpdate == builder) {
                activeWorldUpdate = null;
            }
            if (onComplete != null) {
                onComplete.run();
            }
        });

        activeWorldUpdate = builder;
        if (sync) {
            builder.flushImmediately();
        } else {
            builder.run();
        }
    }

    public boolean move(int fromViewX, int fromViewY, int fromViewZ) {
        int toRight = Math.max(fromViewX, 0);
        int toLeft = Math.abs(Math.min(fromViewX, 0));
        int toTop = Math.max(fromViewY, 0);
        int toBottom = Math.abs(Math.min(fromViewY, 0));
        int toFront = Math.max(fromViewZ, 0);
        int toBack = Math.abs(Math.min(fromViewZ, 0));

        Location oldMiddle = textInstance.getMiddleLocation();
        Location oldTopLeft = textInstance.getTopLeftLocation();
        Location wantedMiddle = GenerateUtil.editLocation(textInstance, oldMiddle,
                toRight, toBottom, toLeft, toTop, toFront, toBack);
        if (wantedMiddle == null || !CompatUtil.isWithinWorldHeight(world, wantedMiddle.getBlockY())) {
            return false;
        }

        textInstance.setMiddleLocation(wantedMiddle);
        updateTopLeftLocation();
        if (!checkSpaceAtCurrentLocation()) {
            textInstance.setMiddleLocation(oldMiddle);
            textInstance.setTopLeftLocation(oldTopLeft);
            return false;
        }

        updatePreview(true);
        return true;
    }

    public void moveToPreviousState() {
        closed = true;
        stopDragToMoveTasks();
        previewRenderer.clear();
        TextInstance previous = textInstance.getPreviousTextInstance();
        if (previous == null) {
            return;
        }
        textInstance = previous;
        if (originalActualMeshRects != null) {
            this.meshRects = originalActualMeshRects;
        } else {
            updateBlockArray();
            updateTopLeftLocation();
        }
        materializeIntoWorld(textInstance, meshRects, false, () -> {
            save(false);
            blinkAroundTheEdge();
            playSound();
        });
    }

    private Location getMiddleLocationFromPlayersSight(Player player, int range) {
        Location eye = player.getEyeLocation();
        Vector normalVector = eye.getDirection().normalize();
        double eyeX = eye.getX();
        double eyeY = eye.getY();
        double eyeZ = eye.getZ();
        double dirX = normalVector.getX();
        double dirY = normalVector.getY();
        double dirZ = normalVector.getZ();

        int lastX = eye.getBlockX();
        int lastY = eye.getBlockY();
        int lastZ = eye.getBlockZ();
        boolean hasPending = !pendingWorldRemoval.isEmpty();

        for (int i = 1; i <= range; i++) {
            int nextX = (int) Math.floor(eyeX + dirX * i);
            int nextY = (int) Math.floor(eyeY + dirY * i);
            int nextZ = (int) Math.floor(eyeZ + dirZ * i);

            if (nextY < worldMinY || nextY >= worldMaxY) {
                // Clamp instead of returning null so drag-to-move never freezes near flat-world floor or build limit
                int clampedY = Math.max(worldMinY, Math.min(worldMaxY - 1, lastY));
                return new Location(world, lastX, clampedY, lastZ);
            }

            if (world.getType(nextX, nextY, nextZ) != Material.AIR
                    && (!hasPending || !pendingWorldRemoval.contains(BlockPos.pack(nextX, nextY, nextZ)))) {
                return new Location(world, lastX, lastY, lastZ);
            }

            lastX = nextX;
            lastY = nextY;
            lastZ = nextZ;

            if (i == range) {
                return new Location(world, lastX, lastY, lastZ);
            }
        }
        return null;
    }

    private void blinkAroundTheEdge() {
        if (!player.isOnline() || !player.getWorld().equals(world)) {
            return;
        }
        if (blocks == null || blocks.length == 0 || blocks[0].length == 0 || textInstance.getTopLeftLocation() == null) {
            return;
        }

        Location topLeft = switch (textInstance.getDirection()) {
            case WEST -> textInstance.getTopLeftLocation().clone().add(1.1, 1.1, -0.1);
            case NORTH -> textInstance.getTopLeftLocation().clone().add(1.1, 1.1, 1.1);
            case SOUTH -> textInstance.getTopLeftLocation().clone().add(-0.1, 1.1, -0.1);
            case EAST -> textInstance.getTopLeftLocation().clone().add(-0.1, 1.1, 1.1);
        };

        double width = blocks[0].length + 0.2;
        double height = blocks.length + 0.2;
        double step = Math.max(0.25, Math.min(1.0, (width + height) / 240.0));

        CompatUtil.spawnLimeDustParticle(player, topLeft);
        for (double c = 0; c <= width; c += step) {
            CompatUtil.spawnLimeDustParticle(player, GenerateUtil.editLocation(textInstance, topLeft, c, 0, 0, 0, 0, 0));
            CompatUtil.spawnLimeDustParticle(player, GenerateUtil.editLocation(textInstance, topLeft, c, height, 0, 0, 0, 0));
        }
        for (double c = 0; c <= height; c += step) {
            CompatUtil.spawnLimeDustParticle(player, GenerateUtil.editLocation(textInstance, topLeft, 0, c, 0, 0, 0, 0));
            CompatUtil.spawnLimeDustParticle(player, GenerateUtil.editLocation(textInstance, topLeft, width, c, 0, 0, 0, 0));
        }
    }

    private void playSound() {
        if (player.isOnline()) {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1F, 2F);
        }
    }

    private void updateTopLeftLocation() {
        if (blocks == null || blocks.length == 0 || blocks[0].length == 0) {
            return;
        }
        int toLeft = blocks[0].length / 2;
        int toTop = blocks.length / 2;
        textInstance.setTopLeftLocation(GenerateUtil.editLocation(textInstance, textInstance.getMiddleLocation(),
                0, 0, toLeft, toTop, 0, 0));
    }

    private void updateBlockArray() {
        GenerateUtil.RenderedText rendered = GenerateUtil.renderText(textInstance);
        this.blocks = rendered.blocks();
        this.meshRects = rendered.rects();
        this.lastCollisionRow = -1;
        this.lastCollisionCol = -1;
    }

    public void destroy() {
        closed = true;
        stopDragToMoveTasks();
        NoMoveWhileGenerateListener.remove(playerUuid);
        previewRenderer.clear();
        if (activeWorldUpdate != null) {
            activeWorldUpdate.flushImmediately();
            activeWorldUpdate = null;
        }
        pendingWorldRemoval.clear();
        playSound();
    }

    public boolean confirm(boolean save) {
        closed = true;
        stopDragToMoveTasks();
        NoMoveWhileGenerateListener.remove(playerUuid);
        previewRenderer.clear();

        if (activeWorldUpdate != null) {
            activeWorldUpdate.flushImmediately();
            activeWorldUpdate = null;
        }
        pendingWorldRemoval.clear();

        hasValidPosition = checkSpaceAtCurrentLocation();
        if (!hasValidPosition) {
            return false;
        }

        materializeIntoWorld(textInstance, meshRects, false, () -> {
            if (save) {
                save(false);
            }
            blinkAroundTheEdge();
            playSound();
        });
        return true;
    }

    public void finalizeOnShutdown() {
        closed = true;
        stopDragToMoveTasks();
        NoMoveWhileGenerateListener.remove(playerUuid);
        previewRenderer.clear();
        if (activeWorldUpdate != null) {
            activeWorldUpdate.flushImmediately();
            activeWorldUpdate = null;
        }
        pendingWorldRemoval.clear();

        hasValidPosition = checkSpaceAtCurrentLocation();
        if (hasValidPosition) {
            materializeIntoWorld(textInstance, meshRects, true, () -> save(true));
        } else if (!isFirstGenerate() && textInstance.getPreviousTextInstance() != null) {
            TextInstance previous = textInstance.getPreviousTextInstance();
            List<GreedyMesher.MeshRect> restoreRects;
            if (originalActualMeshRects != null) {
                restoreRects = originalActualMeshRects;
            } else {
                GenerateUtil.RenderedText prevRendered = GenerateUtil.renderText(previous);
                blocks = prevRendered.blocks();
                restoreRects = prevRendered.rects();
            }
            materializeIntoWorld(previous, restoreRects, true, () -> {
                textInstance = previous;
                meshRects = restoreRects;
                save(true);
            });
        }
    }

    public void reset() {
        updateBlockArray();
        updatePreview(true);
    }

    public int setFontSize(int size) {
        if (size < 9) {
            if (!textInstance.getBlock().hasSlabAndStairs()) return BLOCK_HAS_NO_SLAB_OR_STAIR;
            if (GenerateUtil.isNotTextValidForSpecificFontSize(textInstance.getText())) return TEXT_IS_NOT_VALID_FOR_SPECIFIC_FONT_SIZE;
        }
        textInstance.setFontSize(size);
        updateBlockArray();
        updatePreview(true);
        return VALID;
    }

    public void setLineSpacing(int lineSpacing) {
        textInstance.setLineSpacing(lineSpacing);
        updateBlockArray();
        updatePreview(true);
    }

    public void setPlacementRange(int placementRange) {
        textInstance.setPlacementRange(placementRange);
        refreshBlocksByPlayersSight();
    }

    public boolean setFontStyle(int fontStyle) {
        if (textInstance.getFontSize() < 9) return false;
        textInstance.setFontStyle(fontStyle);
        updateBlockArray();
        updatePreview(true);
        return true;
    }

    public boolean setFont(String fontName) {
        if (textInstance.getFontSize() < 9) return false;
        textInstance.setFontName(fontName);
        updateBlockArray();
        updatePreview(true);
        return true;
    }

    public boolean setBlock(de.philw.textgenerator.ui.value.Block block) {
        if (textInstance.getFontSize() < 9 && !block.hasSlabAndStairs()) return false;
        this.textInstance.setBlock(block);
        updateBlockArray();
        updatePreview(true);
        return true;
    }

    public boolean setText(String newText) {
        if (textInstance.getFontSize() < 9) {
            if (GenerateUtil.isNotTextValidForSpecificFontSize(newText)) return false;
        }
        this.textInstance.setText(newText);
        updateBlockArray();
        updatePreview(true);
        return true;
    }

    public void setDragToMoveTasks(boolean dragToMove) {
        this.textInstance.setDragToMove(dragToMove);
        if (dragToMove) {
            this.previousPlayerLocation = null;
            refreshBlocksByPlayersSight();
            addDragToMoveTasks();
        } else {
            stopDragToMoveTasks();
        }
    }

    public void setUnderline(boolean underline) {
        this.textInstance.setUnderline(underline);
        updateBlockArray();
        updatePreview(true);
    }

    public boolean isNotTheSameAsItWas() {
        return notTheSameAsItWas;
    }

    public boolean isFirstGenerate() {
        return textInstance.getPreviousTextInstance() == null;
    }

    public TextInstance getTextInstance() {
        return textInstance;
    }

    public int getGenerateSuccess() {
        return generateSuccess;
    }
}
