package de.philw.textgenerator.preview;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.Direction;
import de.philw.textgenerator.utils.GenerateUtil;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-player hologram preview rendering individual 1x1 BlockDisplay cubes (unstretched textures,
 * crisp block separation) anchored to a shared origin for smooth translation interpolation.
 * Never interpolates teleports (teleportDuration = 0) so direction flips at 45/90 degrees and
 * re-anchoring never fly through the player.
 */
public class BlockDisplayPreviewRenderer implements TextPreviewRenderer {

    private static final Quaternionf IDENTITY_ROTATION = new Quaternionf();
    private static final Display.Brightness SOFT_BRIGHT = new Display.Brightness(11, 11);

    // Exact 1:1 unit scale so adjacent 1x1 BlockDisplay cubes sit completely flush with zero gaps
    private static final Vector3f UNIT_SCALE_VEC = new Vector3f(1.0f, 1.0f, 1.0f);

    private static final int REANCHOR_DISTANCE = 48;
    private static final int SMOOTH_JUMP_LIMIT = 10;
    private static final int INTERPOLATION_TICKS = 1;

    private final Player player;
    private final World world;
    private final List<BlockDisplay> displays = new ArrayList<>();

    private int anchorX;
    private int anchorY;
    private int anchorZ;
    private boolean hasAnchor;

    private int lastDx;
    private int lastDy;
    private int lastDz;

    private int[] relX = new int[0];
    private int[] relY = new int[0];
    private int[] relZ = new int[0];

    private List<GreedyMesher.MeshRect> lastRects;
    private Direction lastDirection;

    public BlockDisplayPreviewRenderer(Player player, World world) {
        this.player = player;
        this.world = world;
    }

    @Override
    public void update(Location topLeft, Direction direction, String[][] blocks,
                       List<GreedyMesher.MeshRect> rects, boolean validPosition) {
        if (topLeft == null || world == null || rects == null || rects.isEmpty() || !player.isOnline()) {
            clear();
            return;
        }

        int topX = topLeft.getBlockX();
        int topY = topLeft.getBlockY();
        int topZ = topLeft.getBlockZ();

        int blockCount = countCells(rects);
        if (blockCount == 0) {
            clear();
            return;
        }

        boolean sameGeometry = (rects == lastRects)
                && (direction == lastDirection)
                && (displays.size() == blockCount)
                && hasAnchor
                && areAllValid();

        // Fast path: position / collision state update only
        if (sameGeometry) {
            int dx = topX - anchorX;
            int dy = topY - anchorY;
            int dz = topZ - anchorZ;
            boolean needsReanchor = Math.abs(dx) > REANCHOR_DISTANCE
                    || Math.abs(dy) > REANCHOR_DISTANCE
                    || Math.abs(dz) > REANCHOR_DISTANCE;

            if (needsReanchor) {
                // Instant re-anchor (teleportDuration=0, interpolationDuration=0) so entities never fly across screen
                anchorX = topX;
                anchorY = topY;
                anchorZ = topZ;
                lastDx = 0;
                lastDy = 0;
                lastDz = 0;
                Location newAnchor = new Location(world, anchorX, anchorY, anchorZ);
                for (int i = 0; i < displays.size(); i++) {
                    BlockDisplay display = displays.get(i);
                    display.setInterpolationDelay(0);
                    display.setInterpolationDuration(0);
                    display.setTransformation(new Transformation(
                            new Vector3f(relX[i], relY[i], relZ[i]),
                            IDENTITY_ROTATION,
                            UNIT_SCALE_VEC,
                            IDENTITY_ROTATION
                    ));
                    display.teleport(newAnchor);
                }
            } else {
                int stepDist = Math.abs(dx - lastDx) + Math.abs(dy - lastDy) + Math.abs(dz - lastDz);
                int interp = stepDist <= SMOOTH_JUMP_LIMIT ? INTERPOLATION_TICKS : 0;
                lastDx = dx;
                lastDy = dy;
                lastDz = dz;

                for (int i = 0; i < displays.size(); i++) {
                    BlockDisplay display = displays.get(i);
                    display.setInterpolationDelay(0);
                    display.setInterpolationDuration(interp);
                    display.setTransformation(new Transformation(
                            new Vector3f(dx + relX[i], dy + relY[i], dz + relZ[i]),
                            IDENTITY_ROTATION,
                            UNIT_SCALE_VEC,
                            IDENTITY_ROTATION
                    ));
                }
            }
            return;
        }

        // Geometry or direction changed: rebuild individual 1x1 block cache and snap cleanly at new anchor
        displays.removeIf(d -> d == null || !d.isValid() || d.isDead());

        while (displays.size() > blockCount) {
            BlockDisplay excess = displays.remove(displays.size() - 1);
            excess.remove();
        }

        anchorX = topX;
        anchorY = topY;
        anchorZ = topZ;
        hasAnchor = true;
        lastDx = 0;
        lastDy = 0;
        lastDz = 0;

        relX = new int[blockCount];
        relY = new int[blockCount];
        relZ = new int[blockCount];

        // Disable vanilla frustum culling (width=0, height=0 => infinite culling box in vanilla Display)
        // Prevents the hologram from disappearing when anchorY leaves the camera frustum
        float cullWidth = 0.0f;
        float cullHeight = 0.0f;

        Location anchorLoc = new Location(world, anchorX, anchorY, anchorZ);
        TextGenerator plugin = TextGenerator.getInstance();

        int idx = 0;
        for (GreedyMesher.MeshRect rect : rects) {
            String dataStr = rect.blockDataString();
            BlockData data = GenerateUtil.parseBlockData(dataStr);
            if (data == null) {
                continue;
            }

            int baseRow = rect.row();
            int baseCol = rect.col();
            for (int dr = 0; dr < rect.height(); dr++) {
                int r = baseRow + dr;
                int ry = -r;
                for (int dc = 0; dc < rect.width(); dc++) {
                    int c = baseCol + dc;
                    int rx = switch (direction) {
                        case EAST -> c;
                        case WEST -> -c;
                        case NORTH, SOUTH -> 0;
                    };
                    int rz = switch (direction) {
                        case SOUTH -> c;
                        case NORTH -> -c;
                        case EAST, WEST -> 0;
                    };

                    relX[idx] = rx;
                    relY[idx] = ry;
                    relZ[idx] = rz;

                    Transformation transformation = new Transformation(
                            new Vector3f(rx, ry, rz),
                            IDENTITY_ROTATION,
                            UNIT_SCALE_VEC,
                            IDENTITY_ROTATION
                    );

                    if (idx < displays.size()) {
                        BlockDisplay display = displays.get(idx);
                        // Zero teleport & interpolation duration prevents entities flying through the player on 45/90 deg turns
                        CompatUtil.setTeleportDuration(display, 0);
                        display.setInterpolationDelay(0);
                        display.setInterpolationDuration(0);
                        display.setBlock(data);
                        display.setTransformation(transformation);
                        display.setDisplayWidth(cullWidth);
                        display.setDisplayHeight(cullHeight);
                        display.teleport(anchorLoc);
                    } else {
                        BlockDisplay spawned = CompatUtil.spawnConfigured(world, anchorLoc, BlockDisplay.class, display -> {
                            display.setVisibleByDefault(false);
                            display.setPersistent(false);
                            display.setBlock(data);
                            display.setTransformation(transformation);
                            display.setBrightness(SOFT_BRIGHT);
                            display.setShadowRadius(0.0f);
                            display.setShadowStrength(0.0f);
                            display.setViewRange(2.5f);
                            display.setDisplayWidth(cullWidth);
                            display.setDisplayHeight(cullHeight);
                            display.setGlowing(false);
                            CompatUtil.setTeleportDuration(display, 0);
                            display.getPersistentDataContainer().set(
                                    TextGenerator.HOLOGRAM_KEY, PersistentDataType.BYTE, (byte) 1);
                        });
                        player.showEntity(plugin, spawned);
                        displays.add(spawned);
                    }
                    idx++;
                }
            }
        }

        // Trim any unused displays if some BlockData failed to parse
        while (displays.size() > idx) {
            displays.remove(displays.size() - 1).remove();
        }

        lastRects = rects;
        lastDirection = direction;
    }

    public static int countCells(List<GreedyMesher.MeshRect> rects) {
        if (rects == null) {
            return 0;
        }
        int total = 0;
        for (GreedyMesher.MeshRect rect : rects) {
            total += rect.width() * rect.height();
        }
        return total;
    }

    private boolean areAllValid() {
        for (BlockDisplay d : displays) {
            if (d == null || !d.isValid() || d.isDead()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void clear() {
        for (BlockDisplay display : displays) {
            if (display != null && !display.isDead()) {
                display.remove();
            }
        }
        displays.clear();
        hasAnchor = false;
        lastRects = null;
        lastDirection = null;
    }

    @Override
    public boolean isActive() {
        return !displays.isEmpty();
    }
}
