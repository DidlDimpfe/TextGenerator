package de.philw.textgenerator.preview;

import de.philw.textgenerator.utils.BlockPos;
import de.philw.textgenerator.utils.Direction;
import de.philw.textgenerator.utils.GenerateUtil;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Zero-CraftBlock-allocation client-side fake-block preview fallback using player.sendBlockChange(...).
 * Iterates only occupied mesh rectangles and reuses a single mutable Location cursor.
 */
public class FakeBlockPreviewRenderer implements TextPreviewRenderer {

    private final Player player;
    private final World world;
    private final int worldMinY;
    private final int worldMaxY;
    private final Location cursor;
    private final Map<Long, BlockData> sentBlocks = new LinkedHashMap<>();

    public FakeBlockPreviewRenderer(Player player, World world) {
        this.player = player;
        this.world = world;
        this.worldMinY = world != null ? world.getMinHeight() : -64;
        this.worldMaxY = world != null ? world.getMaxHeight() : 320;
        this.cursor = new Location(world, 0, 0, 0);
    }

    @Override
    public void update(Location topLeft, Direction direction, String[][] blocks,
                       List<GreedyMesher.MeshRect> rects, boolean validPosition) {
        if (topLeft == null || world == null || rects == null || rects.isEmpty() || !player.isOnline()) {
            clear();
            return;
        }

        Map<Long, BlockData> nextState = new LinkedHashMap<>(Math.max(64, sentBlocks.size()));
        int topX = topLeft.getBlockX();
        int topY = topLeft.getBlockY();
        int topZ = topLeft.getBlockZ();

        for (GreedyMesher.MeshRect rect : rects) {
            BlockData data = GenerateUtil.parseBlockData(rect.blockDataString());
            if (data == null) {
                continue;
            }
            int baseRow = rect.row();
            int baseCol = rect.col();
            for (int dr = 0; dr < rect.height(); dr++) {
                int y = topY - (baseRow + dr);
                if (y < worldMinY || y >= worldMaxY) {
                    continue;
                }
                for (int dc = 0; dc < rect.width(); dc++) {
                    int col = baseCol + dc;
                    int x = switch (direction) {
                        case EAST -> topX + col;
                        case WEST -> topX - col;
                        case NORTH, SOUTH -> topX;
                    };
                    int z = switch (direction) {
                        case SOUTH -> topZ + col;
                        case NORTH -> topZ - col;
                        case EAST, WEST -> topZ;
                    };
                    nextState.put(BlockPos.pack(x, y, z), data);
                }
            }
        }

        // Restore real world blocks for removed positions using zero-CraftBlock world.getBlockData(x,y,z)
        for (Long oldPos : sentBlocks.keySet()) {
            if (!nextState.containsKey(oldPos)) {
                int y = BlockPos.unpackY(oldPos);
                if (y >= worldMinY && y < worldMaxY) {
                    int x = BlockPos.unpackX(oldPos);
                    int z = BlockPos.unpackZ(oldPos);
                    cursor.setX(x);
                    cursor.setY(y);
                    cursor.setZ(z);
                    player.sendBlockChange(cursor, world.getBlockData(x, y, z));
                }
            }
        }

        // Send only newly added or changed fake blocks
        for (Map.Entry<Long, BlockData> entry : nextState.entrySet()) {
            long pos = entry.getKey();
            BlockData newData = entry.getValue();
            BlockData oldData = sentBlocks.get(pos);
            if (oldData == null || !oldData.equals(newData)) {
                cursor.setX(BlockPos.unpackX(pos));
                cursor.setY(BlockPos.unpackY(pos));
                cursor.setZ(BlockPos.unpackZ(pos));
                player.sendBlockChange(cursor, newData);
            }
        }

        sentBlocks.clear();
        sentBlocks.putAll(nextState);
    }

    @Override
    public void clear() {
        if (player.isOnline() && player.getWorld().equals(world)) {
            for (Long pos : sentBlocks.keySet()) {
                int y = BlockPos.unpackY(pos);
                if (y >= worldMinY && y < worldMaxY) {
                    int x = BlockPos.unpackX(pos);
                    int z = BlockPos.unpackZ(pos);
                    cursor.setX(x);
                    cursor.setY(y);
                    cursor.setZ(z);
                    player.sendBlockChange(cursor, world.getBlockData(x, y, z));
                }
            }
        }
        sentBlocks.clear();
    }

    @Override
    public boolean isActive() {
        return !sentBlocks.isEmpty();
    }
}
