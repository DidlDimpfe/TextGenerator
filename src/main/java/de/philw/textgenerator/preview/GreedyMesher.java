package de.philw.textgenerator.preview;

import de.philw.textgenerator.utils.Direction;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * High-speed 2D greedy mesher using a flat visited bit-array and reference-identity fast paths.
 * Merges adjacent identical full blocks into maximal rectangles, slabs horizontally only,
 * and keeps stairs 1x1 for exact geometry.
 */
public final class GreedyMesher {

    private GreedyMesher() {
    }

    public static List<MeshRect> mesh(String[][] blocks) {
        if (blocks == null || blocks.length == 0 || blocks[0].length == 0) {
            return Collections.emptyList();
        }
        return meshInternal(blocks, null);
    }

    /**
     * Ultra-fast binary greedy mesher for normal fonts (fontSize >= 9) where every non-null cell
     * shares the exact same full-cube block string (skips all String.equals and block-state parsing).
     */
    public static List<MeshRect> meshUniform(String[][] blocks, String uniformBlock) {
        if (blocks == null || blocks.length == 0 || blocks[0].length == 0) {
            return Collections.emptyList();
        }
        return meshInternal(blocks, uniformBlock);
    }

    private static List<MeshRect> meshInternal(String[][] blocks, String uniformBlock) {
        int height = blocks.length;
        int width = blocks[0].length;
        boolean[] visited = new boolean[height * width];
        List<MeshRect> rects = new ArrayList<>(Math.max(16, height * 2));

        if (uniformBlock != null) {
            for (int r = 0; r < height; r++) {
                String[] rowArr = blocks[r];
                int rowBase = r * width;
                for (int c = 0; c < width; c++) {
                    if (rowArr[c] == null || visited[rowBase + c]) {
                        continue;
                    }
                    int rectWidth = 1;
                    while (c + rectWidth < width
                            && rowArr[c + rectWidth] != null
                            && !visited[rowBase + c + rectWidth]) {
                        rectWidth++;
                    }
                    int rectHeight = 1;
                    outer:
                    while (r + rectHeight < height) {
                        String[] nextRow = blocks[r + rectHeight];
                        int nextBase = (r + rectHeight) * width + c;
                        for (int dc = 0; dc < rectWidth; dc++) {
                            if (nextRow[c + dc] == null || visited[nextBase + dc]) {
                                break outer;
                            }
                        }
                        rectHeight++;
                    }
                    for (int dr = 0; dr < rectHeight; dr++) {
                        int fillBase = (r + dr) * width + c;
                        for (int dc = 0; dc < rectWidth; dc++) {
                            visited[fillBase + dc] = true;
                        }
                    }
                    rects.add(new MeshRect(r, c, rectHeight, rectWidth, uniformBlock));
                    c += rectWidth - 1;
                }
            }
            return rects;
        }

        String lastDataRef = null;
        MergeMode lastMode = MergeMode.FULL_2D;

        for (int r = 0; r < height; r++) {
            String[] rowArr = blocks[r];
            int rowBase = r * width;
            for (int c = 0; c < width; c++) {
                String data = rowArr[c];
                if (data == null || visited[rowBase + c]) {
                    continue;
                }

                MergeMode mode;
                if (data == lastDataRef) {
                    mode = lastMode;
                } else {
                    mode = mergeModeFor(data);
                    lastDataRef = data;
                    lastMode = mode;
                }

                if (mode == MergeMode.NONE) {
                    visited[rowBase + c] = true;
                    rects.add(new MeshRect(r, c, 1, 1, data));
                    continue;
                }

                int rectWidth = 1;
                while (c + rectWidth < width) {
                    int idx = rowBase + c + rectWidth;
                    if (visited[idx]) {
                        break;
                    }
                    String candidate = rowArr[c + rectWidth];
                    if (candidate != data && !data.equals(candidate)) {
                        break;
                    }
                    rectWidth++;
                }

                int rectHeight = 1;
                if (mode == MergeMode.FULL_2D) {
                    outer:
                    while (r + rectHeight < height) {
                        String[] nextRow = blocks[r + rectHeight];
                        int nextBase = (r + rectHeight) * width + c;
                        for (int dc = 0; dc < rectWidth; dc++) {
                            if (visited[nextBase + dc]) {
                                break outer;
                            }
                            String candidate = nextRow[c + dc];
                            if (candidate != data && !data.equals(candidate)) {
                                break outer;
                            }
                        }
                        rectHeight++;
                    }
                }

                for (int dr = 0; dr < rectHeight; dr++) {
                    int fillBase = (r + dr) * width + c;
                    for (int dc = 0; dc < rectWidth; dc++) {
                        visited[fillBase + dc] = true;
                    }
                }

                rects.add(new MeshRect(r, c, rectHeight, rectWidth, data));
                c += rectWidth - 1;
            }
        }
        return rects;
    }

    private static MergeMode mergeModeFor(String blockDataString) {
        if (blockDataString.indexOf('[') < 0) {
            return MergeMode.FULL_2D;
        }
        if (blockDataString.contains("_slab[")) {
            return MergeMode.HORIZONTAL_ONLY;
        }
        return MergeMode.NONE;
    }

    public static WorldBox toWorldBox(MeshRect rect, Location topLeft, Direction direction) {
        int topX = topLeft.getBlockX();
        int topY = topLeft.getBlockY();
        int topZ = topLeft.getBlockZ();

        int minY = topY - rect.row() - rect.height() + 1;
        int sizeY = rect.height();

        return switch (direction) {
            case EAST -> new WorldBox(topX + rect.col(), minY, topZ, rect.width(), sizeY, 1);
            case WEST -> new WorldBox(topX - rect.col() - rect.width() + 1, minY, topZ, rect.width(), sizeY, 1);
            case SOUTH -> new WorldBox(topX, minY, topZ + rect.col(), 1, sizeY, rect.width());
            case NORTH -> new WorldBox(topX, minY, topZ - rect.col() - rect.width() + 1, 1, sizeY, rect.width());
        };
    }

    private enum MergeMode {
        FULL_2D,
        HORIZONTAL_ONLY,
        NONE
    }

    public record MeshRect(int row, int col, int height, int width, String blockDataString) {
    }

    public record WorldBox(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
    }
}
