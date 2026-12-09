package de.philw.textgenerator.preview;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.Direction;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders a smooth RGBA translucent TextDisplay overlay around any preview (MC 1.19.4 - 26.1+):
 * - For solid blocks: a sleek 6-face translucent bounding box.
 * - For translucent blocks (Glass, Stained Glass, Ice, Slime, Honey): an 8-bar open-window
 *   perimeter frame with ZERO TextDisplay pixels in front of the glass, preventing vanilla
 *   OpenGL depth-buffer occlusion while keeping crisp green/red validity feedback.
 */
public class TranslucentBoxOverlay {

    private static final float HALF_PI = (float) (Math.PI * 0.5);
    private static final float PI = (float) Math.PI;
    private static final Quaternionf IDENTITY = new Quaternionf();

    private static final float QUAD_SCALE_X = 8.0f;
    private static final float QUAD_SCALE_Y = 4.0f;
    private static final float QUAD_CENTER_X = -0.1f;
    private static final float QUAD_CENTER_Y = -0.5f;

    private static final float BOX_PADDING = 0.06f;
    private static final float FRAME_THICKNESS = 0.16f;
    private static final int REANCHOR_DISTANCE = 48;
    private static final int SMOOTH_JUMP_LIMIT = 10;
    private static final int INTERPOLATION_TICKS = 1;

    private static final Display.Brightness BOX_BRIGHTNESS = new Display.Brightness(15, 15);
    private static final Color VALID_BOX_BG = Color.fromARGB(68, 45, 200, 90);
    private static final Color INVALID_BOX_BG = Color.fromARGB(100, 230, 50, 50);
    private static final Color VALID_FRAME_BG = Color.fromARGB(170, 45, 215, 95);
    private static final Color INVALID_FRAME_BG = Color.fromARGB(200, 235, 50, 50);

    private static final Quaternionf ROT_FRONT = new Quaternionf();
    private static final Quaternionf ROT_BACK = new Quaternionf().rotateY(PI);
    private static final Quaternionf ROT_EAST = new Quaternionf().rotateY(HALF_PI);
    private static final Quaternionf ROT_WEST = new Quaternionf().rotateY(-HALF_PI);
    private static final Quaternionf ROT_TOP = new Quaternionf().rotateX(-HALF_PI);
    private static final Quaternionf ROT_BOTTOM = new Quaternionf().rotateX(HALF_PI);

    private final Player player;
    private final World world;
    private final List<TextDisplay> quads = new ArrayList<>(8);

    private boolean spawned;
    private boolean lastFrameOnly;
    private Direction lastDirection;
    private int anchorX;
    private int anchorY;
    private int anchorZ;
    private int lastCenterX;
    private int lastCenterY;
    private int lastCenterZ;
    private int lastSizeX;
    private int lastSizeY;
    private int lastSizeZ;
    private Boolean lastValid;

    public TranslucentBoxOverlay(Player player, World world) {
        this.player = player;
        this.world = world;
    }

    public void update(Location topLeft, Direction direction, String[][] blocks,
                       boolean validPosition, boolean frameOnly) {
        if (topLeft == null || world == null || blocks == null || blocks.length == 0
                || blocks[0].length == 0 || !player.isOnline()) {
            clear();
            return;
        }

        int gridH = blocks.length;
        int gridW = blocks[0].length;
        int topX = topLeft.getBlockX();
        int topY = topLeft.getBlockY();
        int topZ = topLeft.getBlockZ();

        int minY = topY - gridH + 1;
        int sizeY = gridH;
        int minX;
        int sizeX;
        int minZ;
        int sizeZ;

        switch (direction) {
            case EAST -> {
                minX = topX;
                sizeX = gridW;
                minZ = topZ;
                sizeZ = 1;
            }
            case WEST -> {
                minX = topX - gridW + 1;
                sizeX = gridW;
                minZ = topZ;
                sizeZ = 1;
            }
            case SOUTH -> {
                minX = topX;
                sizeX = 1;
                minZ = topZ;
                sizeZ = gridW;
            }
            case NORTH -> {
                minX = topX;
                sizeX = 1;
                minZ = topZ - gridW + 1;
                sizeZ = gridW;
            }
            default -> {
                return;
            }
        }

        boolean wideAlongX = (direction == Direction.EAST || direction == Direction.WEST);
        float centerX = minX + sizeX * 0.5f;
        float centerY = minY + sizeY * 0.5f;
        float centerZ = minZ + sizeZ * 0.5f;
        float framePad = frameOnly ? (BOX_PADDING + FRAME_THICKNESS) : BOX_PADDING;
        float boxW = sizeX + (wideAlongX ? framePad : BOX_PADDING) * 2f;
        float boxH = sizeY + framePad * 2f;
        float boxD = sizeZ + (wideAlongX ? BOX_PADDING : framePad) * 2f;

        Color bgColor = frameOnly
                ? (validPosition ? VALID_FRAME_BG : INVALID_FRAME_BG)
                : (validPosition ? VALID_BOX_BG : INVALID_BOX_BG);

        int neededQuads = frameOnly ? 8 : 6;
        boolean canReuse = spawned && lastFrameOnly == frameOnly && quads.size() == neededQuads && areAllQuadsValid();

        if (!canReuse) {
            clear();
            anchorX = (int) Math.floor(centerX);
            anchorY = (int) Math.floor(centerY);
            anchorZ = (int) Math.floor(centerZ);
            Location anchorLoc = new Location(world, anchorX, anchorY, anchorZ);
            TextGenerator plugin = TextGenerator.getInstance();

            List<Transformation> transforms = buildTransformations(
                    frameOnly, centerX - anchorX, centerY - anchorY, centerZ - anchorZ, boxW, boxH, boxD, wideAlongX);

            for (Transformation t : transforms) {
                TextDisplay td = CompatUtil.spawnConfigured(world, anchorLoc, TextDisplay.class, entity -> {
                    entity.setVisibleByDefault(false);
                    entity.setPersistent(false);
                    entity.setText(" ");
                    entity.setDefaultBackground(false);
                    entity.setBackgroundColor(bgColor);
                    entity.setBillboard(Display.Billboard.FIXED);
                    entity.setSeeThrough(false);
                    entity.setShadowed(false);
                    entity.setBrightness(BOX_BRIGHTNESS);
                    entity.setShadowRadius(0.0f);
                    entity.setShadowStrength(0.0f);
                    entity.setViewRange(2.5f);
                    entity.setDisplayWidth(0.0f);
                    entity.setDisplayHeight(0.0f);
                    entity.setTransformation(t);
                    CompatUtil.setTeleportDuration(entity, 0);
                    entity.getPersistentDataContainer().set(
                            TextGenerator.HOLOGRAM_KEY, PersistentDataType.BYTE, (byte) 1);
                });
                player.showEntity(plugin, td);
                quads.add(td);
            }
            spawned = true;
            lastFrameOnly = frameOnly;
            lastDirection = direction;
            lastCenterX = (int) Math.floor(centerX);
            lastCenterY = (int) Math.floor(centerY);
            lastCenterZ = (int) Math.floor(centerZ);
            lastSizeX = sizeX;
            lastSizeY = sizeY;
            lastSizeZ = sizeZ;
            lastValid = validPosition;
            return;
        }

        int curCX = (int) Math.floor(centerX);
        int curCY = (int) Math.floor(centerY);
        int curCZ = (int) Math.floor(centerZ);
        boolean sizeChanged = (sizeX != lastSizeX || sizeY != lastSizeY || sizeZ != lastSizeZ || direction != lastDirection);
        boolean needsReanchor = Math.abs(curCX - anchorX) > REANCHOR_DISTANCE
                || Math.abs(curCY - anchorY) > REANCHOR_DISTANCE
                || Math.abs(curCZ - anchorZ) > REANCHOR_DISTANCE;
        boolean colorChanged = (lastValid == null || lastValid != validPosition);

        if (needsReanchor) {
            anchorX = curCX;
            anchorY = curCY;
            anchorZ = curCZ;
            Location newAnchor = new Location(world, anchorX, anchorY, anchorZ);
            List<Transformation> transforms = buildTransformations(
                    frameOnly, centerX - anchorX, centerY - anchorY, centerZ - anchorZ, boxW, boxH, boxD, wideAlongX);
            for (int i = 0; i < quads.size(); i++) {
                TextDisplay td = quads.get(i);
                td.setInterpolationDelay(0);
                td.setInterpolationDuration(0);
                td.setTransformation(transforms.get(i));
                td.teleport(newAnchor);
                if (colorChanged) {
                    td.setBackgroundColor(bgColor);
                }
            }
        } else {
            int stepDist = Math.abs(curCX - lastCenterX) + Math.abs(curCY - lastCenterY) + Math.abs(curCZ - lastCenterZ);
            int interp = (!sizeChanged && stepDist <= SMOOTH_JUMP_LIMIT) ? INTERPOLATION_TICKS : 0;
            List<Transformation> transforms = buildTransformations(
                    frameOnly, centerX - anchorX, centerY - anchorY, centerZ - anchorZ, boxW, boxH, boxD, wideAlongX);
            for (int i = 0; i < quads.size(); i++) {
                TextDisplay td = quads.get(i);
                td.setInterpolationDelay(0);
                td.setInterpolationDuration(interp);
                td.setTransformation(transforms.get(i));
                if (colorChanged) {
                    td.setBackgroundColor(bgColor);
                }
            }
        }

        lastDirection = direction;
        lastCenterX = curCX;
        lastCenterY = curCY;
        lastCenterZ = curCZ;
        lastSizeX = sizeX;
        lastSizeY = sizeY;
        lastSizeZ = sizeZ;
        lastValid = validPosition;
    }

    private List<Transformation> buildTransformations(boolean frameOnly, float ox, float oy, float oz,
                                                      float boxW, float boxH, float boxD, boolean wideAlongX) {
        float halfW = boxW * 0.5f;
        float halfH = boxH * 0.5f;
        float halfD = boxD * 0.5f;

        if (!frameOnly) {
            List<Transformation> list = new ArrayList<>(6);
            list.add(buildQuad(ox, oy, oz + halfD, boxW, boxH, ROT_FRONT));
            list.add(buildQuad(ox, oy, oz - halfD, boxW, boxH, ROT_BACK));
            list.add(buildQuad(ox + halfW, oy, oz, boxD, boxH, ROT_EAST));
            list.add(buildQuad(ox - halfW, oy, oz, boxD, boxH, ROT_WEST));
            list.add(buildQuad(ox, oy + halfH, oz, boxW, boxD, ROT_TOP));
            list.add(buildQuad(ox, oy - halfH, oz, boxW, boxD, ROT_BOTTOM));
            return list;
        }

        // Open-window 8-bar perimeter frame (4 bars on each wide face) so translucent glass interior is never occluded
        List<Transformation> list = new ArrayList<>(8);
        float t = FRAME_THICKNESS;
        float innerH = Math.max(0.05f, boxH - 2f * t);
        if (wideAlongX) {
            for (int side = 0; side < 2; side++) {
                float fz = side == 0 ? (oz + halfD) : (oz - halfD);
                Quaternionf rot = side == 0 ? ROT_FRONT : ROT_BACK;
                list.add(buildQuad(ox, oy + halfH - t * 0.5f, fz, boxW, t, rot));
                list.add(buildQuad(ox, oy - halfH + t * 0.5f, fz, boxW, t, rot));
                list.add(buildQuad(ox - halfW + t * 0.5f, oy, fz, t, innerH, rot));
                list.add(buildQuad(ox + halfW - t * 0.5f, oy, fz, t, innerH, rot));
            }
        } else {
            for (int side = 0; side < 2; side++) {
                float fx = side == 0 ? (ox + halfW) : (ox - halfW);
                Quaternionf rot = side == 0 ? ROT_EAST : ROT_WEST;
                list.add(buildQuad(fx, oy + halfH - t * 0.5f, oz, boxD, t, rot));
                list.add(buildQuad(fx, oy - halfH + t * 0.5f, oz, boxD, t, rot));
                list.add(buildQuad(fx, oy, oz + halfD - t * 0.5f, t, innerH, rot));
                list.add(buildQuad(fx, oy, oz - halfD + t * 0.5f, t, innerH, rot));
            }
        }
        return list;
    }

    private Transformation buildQuad(float fx, float fy, float fz, float quadW, float quadH, Quaternionf rot) {
        Vector3f localCenterFix = new Vector3f(QUAD_CENTER_X * quadW, QUAD_CENTER_Y * quadH, 0.0f);
        rot.transform(localCenterFix);
        Vector3f translation = new Vector3f(
                fx + localCenterFix.x,
                fy + localCenterFix.y,
                fz + localCenterFix.z
        );
        Vector3f scale = new Vector3f(QUAD_SCALE_X * quadW, QUAD_SCALE_Y * quadH, 1.0f);
        return new Transformation(translation, new Quaternionf(rot), scale, IDENTITY);
    }

    private boolean areAllQuadsValid() {
        for (TextDisplay td : quads) {
            if (td == null || !td.isValid() || td.isDead()) {
                return false;
            }
        }
        return true;
    }

    public void clear() {
        for (TextDisplay td : quads) {
            if (td != null && !td.isDead()) {
                td.remove();
            }
        }
        quads.clear();
        spawned = false;
        lastValid = null;
    }

    public boolean isActive() {
        return spawned;
    }
}
