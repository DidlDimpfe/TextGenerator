package de.philw.textgenerator.font;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.listener.NoMoveWhileGenerateListener;
import de.philw.textgenerator.manager.ConfigManager;
import de.philw.textgenerator.manager.GeneratedTextsManager;
import de.philw.textgenerator.manager.MessagesManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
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
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CurrentEditedText {

    public static final int BLOCK_HAS_NO_SLAB_OR_STAIR = 0;
    public static final int TEXT_IS_NOT_VALID_FOR_SPECIFIC_FONT_SIZE = 1;
    public static final int VALID = 2;
    public static final int WOULD_OVERRIDE_OTHER_BLOCKS = 3;

    private static final BlockData REDSTONE_MARKER_DATA = Material.REDSTONE_BLOCK.createBlockData();

    private final Player player;
    private final UUID playerUuid;
    private final World world;
    private final List<BukkitTask> dragToMoveTasks = new ArrayList<>();
    private final Map<Long, BlockData> currentlyPlacedBlocks = new LinkedHashMap<>();

    private TextInstance textInstance;
    private String[][] blocks;
    private FastBlockUpdate activeUpdate;
    private int nonAirBlockCount;
    private int generateSuccess;
    private boolean hasValidPosition;
    private boolean notTheSameAsItWas;
    private Location previousPlayerLocation;

    public CurrentEditedText(Player player, String wantedText) { // For first Generate
        this.player = player;
        this.playerUuid = player.getUniqueId();
        this.world = player.getWorld();
        this.previousPlayerLocation = player.getLocation().clone();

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
        NoMoveWhileGenerateListener.add(playerUuid);
        updateBlocksInWorld(false, () -> {
            NoMoveWhileGenerateListener.remove(playerUuid);
            if (hasValidPosition) {
                blinkAroundTheEdge();
                playSound();
            }
        });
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
        this.previousPlayerLocation = player.getLocation().clone();

        textInstance.setPlacementRange(PlayerSettingsManager.getPlacementRange(playerUuid));
        textInstance.setDragToMove(false);
        this.textInstance = textInstance;

        updateBlockArray();
        this.notTheSameAsItWas = false;
        this.hasValidPosition = true;

        for (int heightIndex = 0; heightIndex < blocks.length; heightIndex++) {
            for (int widthIndex = 0; widthIndex < blocks[0].length; widthIndex++) {
                String expected = blocks[heightIndex][widthIndex];
                if (expected == null) {
                    continue;
                }
                Location blockLoc = GenerateUtil.editLocation(textInstance,
                        textInstance.getTopLeftLocation(), widthIndex, heightIndex, 0, 0, 0, 0);
                if (blockLoc == null || !CompatUtil.isWithinWorldHeight(world, blockLoc.getBlockY())) {
                    notTheSameAsItWas = true;
                    continue;
                }
                Block worldBlock = world.getBlockAt(blockLoc);
                BlockData actualData = worldBlock.getBlockData();
                long packed = BlockPos.pack(blockLoc);

                if (actualData.getMaterial() == Material.AIR) {
                    notTheSameAsItWas = true;
                    continue;
                }

                currentlyPlacedBlocks.put(packed, actualData);
                ActiveBlocksTracker.claim(world, packed, playerUuid);

                if (!actualData.getAsString().contains(expected)) {
                    notTheSameAsItWas = true;
                }
            }
        }
        blinkAroundTheEdge();
        playSound();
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
        dragToMoveTasks.add(Bukkit.getScheduler().runTaskTimer(TextGenerator.getInstance(), () -> {
            if (!player.isOnline() || !player.getWorld().equals(world)) {
                return;
            }
            Location currentLoc = player.getLocation();
            boolean sameWorld = previousPlayerLocation != null
                    && currentLoc.getWorld() != null
                    && currentLoc.getWorld().equals(previousPlayerLocation.getWorld());

            // Lag protection for very large texts: wait until the player pauses movement/turning
            if (nonAirBlockCount > 10000) {
                if (!sameWorld || !currentLoc.equals(previousPlayerLocation)) {
                    previousPlayerLocation = currentLoc.clone();
                    return;
                }
            } else if (nonAirBlockCount > 5000) {
                if (!sameWorld
                        || !currentLoc.getDirection().equals(previousPlayerLocation.getDirection())
                        || currentLoc.distanceSquared(previousPlayerLocation) > 1.0) {
                    previousPlayerLocation = currentLoc.clone();
                    return;
                }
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
            // Stairs need updated facing metadata when direction changes
            if (textInstance.getFontSize() < 9) {
                updateBlockArray();
            }
        }
        textInstance.setMiddleLocation(newMiddleLocation);
        updateBlocksInWorld(true, null);
    }

    public void updateBlocksInWorld(boolean sendMessage) {
        updateBlocksInWorld(sendMessage, null);
    }

    private void updateBlocksInWorld(boolean sendMessage, Runnable onComplete) {
        updateTopLeftLocation();

        if (activeUpdate != null) {
            activeUpdate.cancel();
            activeUpdate = null;
        }

        Map<Long, BlockData> targetBlocks = computeTargetBlocks();
        boolean valid = targetBlocks != null && checkSpaceForTarget(targetBlocks);

        if (!valid) {
            hasValidPosition = false;
            Map<Long, BlockData> markerTarget = new LinkedHashMap<>(1);
            Location mid = textInstance.getMiddleLocation();
            if (mid != null && CompatUtil.isWithinWorldHeight(world, mid.getBlockY())) {
                long midPacked = BlockPos.pack(mid);
                Block midBlock = BlockPos.getBlock(world, midPacked);
                // Only place the redstone error marker if it will NOT overwrite a foreign block
                if (midBlock.getType() == Material.AIR || currentlyPlacedBlocks.containsKey(midPacked)) {
                    markerTarget.put(midPacked, REDSTONE_MARKER_DATA);
                }
            }
            applyDiff(markerTarget, onComplete);

            if (sendMessage) {
                player.sendMessage(MessagesManager.getMessage("textCannotBeBuildBecauseItWouldOverrideOtherBlocks"));
            } else {
                generateSuccess = WOULD_OVERRIDE_OTHER_BLOCKS;
            }
            return;
        }

        hasValidPosition = true;
        applyDiff(targetBlocks, onComplete);
    }

    private Map<Long, BlockData> computeTargetBlocks() {
        Location topLeft = textInstance.getTopLeftLocation();
        if (topLeft == null || blocks == null || blocks.length == 0 || blocks[0].length == 0) {
            return null;
        }

        Map<Long, BlockData> target = new LinkedHashMap<>(Math.max(16, nonAirBlockCount * 2));
        for (int heightIndex = 0; heightIndex < blocks.length; heightIndex++) {
            String[] row = blocks[heightIndex];
            for (int widthIndex = 0; widthIndex < row.length; widthIndex++) {
                String dataStr = row[widthIndex];
                if (dataStr == null) {
                    continue;
                }
                Location loc = GenerateUtil.editLocation(textInstance, topLeft, widthIndex, heightIndex, 0, 0, 0, 0);
                if (loc == null || !CompatUtil.isWithinWorldHeight(world, loc.getBlockY())) {
                    return null;
                }
                BlockData blockData = GenerateUtil.parseBlockData(dataStr);
                if (blockData != null) {
                    target.put(BlockPos.pack(loc), blockData);
                }
            }
        }
        return target;
    }

    private boolean checkSpaceForTarget(Map<Long, BlockData> targetBlocks) {
        for (long packed : targetBlocks.keySet()) {
            if (currentlyPlacedBlocks.containsKey(packed)) {
                continue;
            }
            Block block = BlockPos.getBlock(world, packed);
            if (block.getType() != Material.AIR) {
                return false;
            }
            // Also do not collide with another player's active preview
            if (ActiveBlocksTracker.isPreviewBlock(block) && !ActiveBlocksTracker.isOwnedBy(world, packed, playerUuid)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Computes and schedules only the changed blocks between currentlyPlacedBlocks and targetBlocks.
     */
    private void applyDiff(Map<Long, BlockData> targetBlocks, Runnable onComplete) {
        FastBlockUpdate update = new FastBlockUpdate(
                TextGenerator.getInstance(),
                world,
                ConfigManager.getMaxBlocksPerTick(),
                ConfigManager.getMaxTickTimeNanos()
        );

        // 1. Remove blocks no longer in the target shape
        for (Long oldPos : currentlyPlacedBlocks.keySet()) {
            if (!targetBlocks.containsKey(oldPos)) {
                update.addBlock(oldPos, FastBlockUpdate.AIR_DATA);
            }
        }

        // 2. Place only new or changed blocks
        for (Map.Entry<Long, BlockData> entry : targetBlocks.entrySet()) {
            long pos = entry.getKey();
            BlockData newData = entry.getValue();
            BlockData existingData = currentlyPlacedBlocks.get(pos);
            if (existingData == null || !existingData.equals(newData)) {
                update.addBlock(pos, newData);
            }
        }

        update.setOnBlockApplied((packedPos, appliedData) -> {
            if (appliedData.getMaterial() == Material.AIR) {
                currentlyPlacedBlocks.remove(packedPos);
                ActiveBlocksTracker.release(world, packedPos, playerUuid);
            } else {
                currentlyPlacedBlocks.put(packedPos, appliedData);
                ActiveBlocksTracker.claim(world, packedPos, playerUuid);
            }
        });

        update.setOnComplete(() -> {
            if (activeUpdate == update) {
                activeUpdate = null;
            }
            if (onComplete != null) {
                onComplete.run();
            }
        });

        activeUpdate = update;
        update.run();
    }

    public void releaseTrackedBlocks() {
        ActiveBlocksTracker.releaseAll(world, currentlyPlacedBlocks.keySet(), playerUuid);
        currentlyPlacedBlocks.clear();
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

        // Validate full text bounds & collisions before committing the move
        textInstance.setMiddleLocation(wantedMiddle);
        updateTopLeftLocation();
        Map<Long, BlockData> candidateTarget = computeTargetBlocks();
        if (candidateTarget == null || !checkSpaceForTarget(candidateTarget)) {
            textInstance.setMiddleLocation(oldMiddle);
            textInstance.setTopLeftLocation(oldTopLeft);
            return false;
        }

        updateBlocksInWorld(true, null);
        return true;
    }

    public void moveToPreviousState() {
        stopDragToMoveTasks();
        TextInstance previous = textInstance.getPreviousTextInstance();
        if (previous == null) {
            destroy();
            return;
        }
        textInstance = previous;
        updateBlockArray();
        updateBlocksInWorld(false, () -> {
            if (hasValidPosition) {
                save(false);
                releaseTrackedBlocks();
                blinkAroundTheEdge();
                playSound();
            } else {
                releaseTrackedBlocks();
            }
        });
    }

    private Location getMiddleLocationFromPlayersSight(Player player, int range) {
        Location eye = player.getEyeLocation();
        Vector normalVector = eye.getDirection().normalize();

        int lastX = eye.getBlockX();
        int lastY = eye.getBlockY();
        int lastZ = eye.getBlockZ();

        for (int i = 1; i <= range; i++) {
            int nextX = (int) Math.floor(eye.getX() + normalVector.getX() * i);
            int nextY = (int) Math.floor(eye.getY() + normalVector.getY() * i);
            int nextZ = (int) Math.floor(eye.getZ() + normalVector.getZ() * i);

            if (!CompatUtil.isWithinWorldHeight(world, nextY)) {
                return null;
            }

            long packed = BlockPos.pack(nextX, nextY, nextZ);
            Block block = world.getBlockAt(nextX, nextY, nextZ);
            if (block.getType() != Material.AIR && !currentlyPlacedBlocks.containsKey(packed)) {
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
        if (!hasValidPosition || !player.isOnline() || !player.getWorld().equals(world)) {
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
        // Scale particle spacing slightly for huge texts to avoid client particle spam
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
        this.blocks = GenerateUtil.getBlocks(textInstance);
        int count = 0;
        for (String[] row : blocks) {
            for (String cell : row) {
                if (cell != null) {
                    count++;
                }
            }
        }
        this.nonAirBlockCount = count;
    }

    public void destroy() {
        stopDragToMoveTasks();
        NoMoveWhileGenerateListener.remove(playerUuid);
        if (activeUpdate != null) {
            activeUpdate.cancel();
            activeUpdate = null;
        }
        applyDiff(Map.of(), () -> {
            releaseTrackedBlocks();
            playSound();
        });
    }

    public boolean confirm(boolean save) {
        stopDragToMoveTasks();
        NoMoveWhileGenerateListener.remove(playerUuid);

        boolean valid = hasValidPosition;
        Runnable finalizeAction = () -> {
            if (valid) {
                releaseTrackedBlocks();
                if (save) {
                    save(false);
                }
                blinkAroundTheEdge();
                playSound();
            } else {
                // Remove error marker block cleanly
                applyDiff(Map.of(), this::releaseTrackedBlocks);
            }
        };

        if (activeUpdate != null && activeUpdate.isRunning()) {
            activeUpdate.setOnComplete(() -> {
                activeUpdate = null;
                finalizeAction.run();
            });
        } else {
            finalizeAction.run();
        }
        return valid;
    }

    /**
     * Synchronous finalization safe to call from JavaPlugin#onDisable() without scheduling Bukkit tasks.
     */
    public void finalizeOnShutdown() {
        stopDragToMoveTasks();
        NoMoveWhileGenerateListener.remove(playerUuid);
        if (activeUpdate != null) {
            activeUpdate.flushImmediately();
            activeUpdate = null;
        }
        if (hasValidPosition) {
            save(true);
        } else {
            // Clear any error marker synchronously
            for (Long pos : new ArrayList<>(currentlyPlacedBlocks.keySet())) {
                int y = BlockPos.unpackY(pos);
                if (CompatUtil.isWithinWorldHeight(world, y)) {
                    BlockPos.getBlock(world, pos).setBlockData(FastBlockUpdate.AIR_DATA, false);
                }
            }
        }
        releaseTrackedBlocks();
    }

    public void reset() {
        if (activeUpdate != null) {
            activeUpdate.cancel();
            activeUpdate = null;
        }
        // Clear existing blocks and rebuild cleanly
        applyDiff(Map.of(), () -> updateBlocksInWorld(true, null));
    }

    public int setFontSize(int size) {
        if (size < 9) {
            if (!textInstance.getBlock().hasSlabAndStairs()) return BLOCK_HAS_NO_SLAB_OR_STAIR;
            if (GenerateUtil.isNotTextValidForSpecificFontSize(textInstance.getText())) return TEXT_IS_NOT_VALID_FOR_SPECIFIC_FONT_SIZE;
        }
        textInstance.setFontSize(size);
        updateBlockArray();
        updateBlocksInWorld(true, null);
        return VALID;
    }

    public void setLineSpacing(int lineSpacing) {
        textInstance.setLineSpacing(lineSpacing);
        updateBlockArray();
        updateBlocksInWorld(true, null);
    }

    public void setPlacementRange(int placementRange) {
        textInstance.setPlacementRange(placementRange);
        refreshBlocksByPlayersSight();
    }

    public boolean setFontStyle(int fontStyle) {
        if (textInstance.getFontSize() < 9) return false;
        textInstance.setFontStyle(fontStyle);
        updateBlockArray();
        updateBlocksInWorld(true, null);
        return true;
    }

    public boolean setFont(String fontName) {
        if (textInstance.getFontSize() < 9) return false;
        textInstance.setFontName(fontName);
        updateBlockArray();
        updateBlocksInWorld(true, null);
        return true;
    }

    public boolean setBlock(de.philw.textgenerator.ui.value.Block block) {
        if (textInstance.getFontSize() < 9 && !block.hasSlabAndStairs()) return false;
        this.textInstance.setBlock(block);
        updateBlockArray();
        updateBlocksInWorld(true, null);
        return true;
    }

    public boolean setText(String newText) {
        if (textInstance.getFontSize() < 9) {
            if (GenerateUtil.isNotTextValidForSpecificFontSize(newText)) return false;
        }
        this.textInstance.setText(newText);
        updateBlockArray();
        updateBlocksInWorld(true, null);
        return true;
    }

    public void setDragToMoveTasks(boolean dragToMove) {
        this.textInstance.setDragToMove(dragToMove);
        this.textInstance.setDirection(resolveTextDirection(player));
        if (dragToMove) {
            addDragToMoveTasks();
        } else {
            stopDragToMoveTasks();
        }
    }

    public void setUnderline(boolean underline) {
        this.textInstance.setUnderline(underline);
        updateBlockArray();
        updateBlocksInWorld(true, null);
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
