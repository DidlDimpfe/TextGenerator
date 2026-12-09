package de.philw.textgenerator.preview;

import de.philw.textgenerator.manager.ConfigManager;
import de.philw.textgenerator.ui.value.Block;
import de.philw.textgenerator.utils.Direction;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Combines individual 1x1 BlockDisplay previews (for solid blocks up to maxHologramEntities)
 * or native chunk-rendered client-side fake blocks (for translucent glass/ice/slime/honey blocks
 * and huge texts) with a smooth RGBA TextDisplay overlay (full 6-face box for solid blocks,
 * open-window 8-bar perimeter frame for translucent blocks to prevent depth-buffer occlusion).
 */
public class HybridPreviewRenderer implements TextPreviewRenderer {

    private final BlockDisplayPreviewRenderer displayRenderer;
    private final FakeBlockPreviewRenderer fakeBlockRenderer;
    private final TranslucentBoxOverlay boxOverlay;
    private TextPreviewRenderer activeRenderer;

    public HybridPreviewRenderer(Player player, World world) {
        this.displayRenderer = new BlockDisplayPreviewRenderer(player, world);
        this.fakeBlockRenderer = new FakeBlockPreviewRenderer(player, world);
        this.boxOverlay = new TranslucentBoxOverlay(player, world);
    }

    @Override
    public void update(Location topLeft, Direction direction, String[][] blocks,
                       List<GreedyMesher.MeshRect> rects, boolean validPosition) {
        int blockCount = BlockDisplayPreviewRenderer.countCells(rects);
        if (blockCount == 0) {
            clear();
            return;
        }

        boolean translucent = isTranslucentPreview(rects);
        // Translucent blocks (glass, stained glass, ice, slime, honey) always use native chunk-rendered
        // FakeBlockPreviewRenderer so they never vanish due to vanilla BlockDisplay translucent sorting bugs
        boolean useBlockDisplay = !translucent
                && ConfigManager.isHologramPreviewEnabled()
                && blockCount <= ConfigManager.getMaxHologramEntities();

        TextPreviewRenderer desired = useBlockDisplay ? displayRenderer : fakeBlockRenderer;
        if (activeRenderer != null && activeRenderer != desired) {
            activeRenderer.clear();
        }
        activeRenderer = desired;
        activeRenderer.update(topLeft, direction, blocks, rects, validPosition);

        // Translucent blocks get an open-window perimeter frame; solid blocks get the smooth 6-face translucent box
        boxOverlay.update(topLeft, direction, blocks, validPosition, translucent);
    }

    private static boolean isTranslucentPreview(List<GreedyMesher.MeshRect> rects) {
        if (rects == null || rects.isEmpty()) {
            return false;
        }
        return Block.isTranslucentBlockData(rects.get(0).blockDataString());
    }

    @Override
    public void clear() {
        if (displayRenderer.isActive()) {
            displayRenderer.clear();
        }
        if (fakeBlockRenderer.isActive()) {
            fakeBlockRenderer.clear();
        }
        if (boxOverlay.isActive()) {
            boxOverlay.clear();
        }
        activeRenderer = null;
    }

    @Override
    public boolean isActive() {
        return (activeRenderer != null && activeRenderer.isActive()) || boxOverlay.isActive();
    }
}
