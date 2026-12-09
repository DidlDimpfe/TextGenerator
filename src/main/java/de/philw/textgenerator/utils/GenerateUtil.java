package de.philw.textgenerator.utils;

import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.font.specificFontSize.SpecificFontSize;
import de.philw.textgenerator.manager.FontManager;
import de.philw.textgenerator.manager.GeneratedTextsManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.preview.GreedyMesher;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GenerateUtil {

    private static final Map<String, BlockData> BLOCK_DATA_CACHE = new ConcurrentHashMap<>();
    private static final Map<FontKey, Font> FONT_CACHE = new ConcurrentHashMap<>();
    private static final int RENDER_CACHE_LIMIT = 48;
    private static final Map<RenderKey, RenderedText> RENDER_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(RENDER_CACHE_LIMIT + 1, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<RenderKey, RenderedText> eldest) {
                    return size() > RENDER_CACHE_LIMIT;
                }
            }
    );

    // Reusable scratch TYPE_INT_RGB canvas (native accelerated drawGlyphList + zero per-render BufferedImage allocation)
    private static final Object RASTER_LOCK = new Object();
    private static BufferedImage scratchCanvas = new BufferedImage(512, 128, BufferedImage.TYPE_INT_RGB);
    private static int[] scratchPixels = ((DataBufferInt) scratchCanvas.getRaster().getDataBuffer()).getData();

    private GenerateUtil() {
    }

    private static void ensureScratchCanvas(int neededW, int neededH) {
        if (scratchCanvas.getWidth() >= neededW && scratchCanvas.getHeight() >= neededH) {
            return;
        }
        int newW = Math.max(scratchCanvas.getWidth(), Math.max(neededW, 512));
        int newH = Math.max(scratchCanvas.getHeight(), Math.max(neededH, 128));
        scratchCanvas = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        scratchPixels = ((DataBufferInt) scratchCanvas.getRaster().getDataBuffer()).getData();
    }

    public static BlockData parseBlockData(String blockDataString) {
        if (blockDataString == null) {
            return null;
        }
        return BLOCK_DATA_CACHE.computeIfAbsent(blockDataString, Bukkit::createBlockData);
    }

    public static void clearCaches() {
        BLOCK_DATA_CACHE.clear();
        FONT_CACHE.clear();
        RENDER_CACHE.clear();
    }

    private static Font getCachedFont(String fontName, int fontStyle, int fontSize, boolean underline) {
        String resolved = FontManager.resolveRenderableFontName(fontName);
        FontKey key = new FontKey(resolved, fontStyle, fontSize, underline);
        return FONT_CACHE.computeIfAbsent(key, k -> {
            Font base = new Font(k.name(), k.style(), k.size());
            if (!k.underline()) {
                return base;
            }
            Map<TextAttribute, Object> attrs = new HashMap<>(2);
            attrs.put(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON);
            return base.deriveFont(attrs);
        });
    }

    /**
     * Returns a cached RenderedText bundle (2D grid + greedy-meshed rectangles) for instant re-renders.
     */
    public static RenderedText renderText(TextInstance textInstance) {
        boolean isSmall = textInstance.getFontSize() < 9;
        RenderKey key = new RenderKey(
                textInstance.getText(),
                isSmall ? "" : FontManager.resolveRenderableFontName(textInstance.getFontName()),
                textInstance.getFontSize(),
                isSmall ? 0 : textInstance.getFontStyle(),
                textInstance.isUnderline(),
                textInstance.getLineSpacing(),
                textInstance.getBlock().name(),
                isSmall ? textInstance.getDirection() : null
        );
        RenderedText cached = RENDER_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        String[][] blocks = getBlocksUncached(textInstance);
        List<GreedyMesher.MeshRect> rects = isSmall
                ? GreedyMesher.mesh(blocks)
                : GreedyMesher.meshUniform(blocks, textInstance.getBlock().getNormalBlock());
        RenderedText rendered = new RenderedText(blocks, rects);
        RENDER_CACHE.put(key, rendered);
        return rendered;
    }

    public static String[][] getBlocks(TextInstance textInstance) {
        return renderText(textInstance).blocks();
    }

    /**
     * Reused TYPE_INT_RGB scratch canvas with direct DataBufferInt reads:
     * uses Java2D's accelerated IntRgb glyph loop while allocating zero BufferedImages per render.
     */
    public static String[][] getBlocksUncached(TextInstance textInstance) {
        if (textInstance.getFontSize() < 9) {
            return getBlocksFromSpecificFontSize(textInstance);
        }

        String text = textInstance.getText();
        int fontSize = textInstance.getFontSize();
        Font font = getCachedFont(textInstance.getFontName(), textInstance.getFontStyle(), fontSize, textInstance.isUnderline());
        String normalBlock = textInstance.getBlock().getNormalBlock();

        String[] rawLines = text.split("\\\\n", -1);
        int spaceBetween = Math.max(0, textInstance.getLineSpacing());

        synchronized (RASTER_LOCK) {
            int lineHeight;
            int ascent;
            int maxLineW = 1;
            int[] lineWidths = new int[rawLines.length];

            Graphics2D mg = scratchCanvas.createGraphics();
            try {
                mg.setFont(font);
                FontMetrics fm = mg.getFontMetrics();
                lineHeight = Math.max(1, fm.getHeight());
                ascent = fm.getAscent();
                for (int i = 0; i < rawLines.length; i++) {
                    int w = fm.stringWidth(rawLines[i]);
                    lineWidths[i] = w;
                    if (w > maxLineW) {
                        maxLineW = w;
                    }
                }
            } finally {
                mg.dispose();
            }

            // Generous padding prevents overhanging italic/script glyphs (Pacifico, Lobster, Bangers, etc.) from clipping
            int padX = Math.max(8, fontSize / 2);
            int padY = Math.max(4, fontSize / 4);
            int paddedLineH = lineHeight + padY * 2;
            int paddedMaxW = maxLineW + padX * 2;

            // Draw all lines stacked in a single reused canvas so we only create ONE Graphics2D total
            int nonEmptyCount = 0;
            for (int w : lineWidths) {
                if (w > 0) nonEmptyCount++;
            }
            int neededH = Math.max(paddedLineH, nonEmptyCount * paddedLineH);
            ensureScratchCanvas(paddedMaxW, neededH);

            int stride = scratchCanvas.getWidth();
            int[] pixels = scratchPixels;

            // Clear only the exact rectangle we will draw into
            for (int r = 0; r < neededH; r++) {
                int off = r * stride;
                Arrays.fill(pixels, off, off + paddedMaxW, 0);
            }

            if (nonEmptyCount > 0) {
                Graphics2D g = scratchCanvas.createGraphics();
                try {
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
                    g.setFont(font);
                    g.setColor(Color.WHITE);
                    int band = 0;
                    for (int i = 0; i < rawLines.length; i++) {
                        if (lineWidths[i] > 0) {
                            g.drawString(rawLines[i], padX, band * paddedLineH + padY + ascent);
                            band++;
                        }
                    }
                } finally {
                    g.dispose();
                }
            }

            List<RasterBand> bands = new ArrayList<>(rawLines.length);
            int maxTrimmedWidth = 1;
            int totalHeight = 0;
            int band = 0;

            for (int i = 0; i < rawLines.length; i++) {
                int w = lineWidths[i];
                if (w <= 0) {
                    int blankH = Math.max(1, fontSize / 2);
                    bands.add(new RasterBand(false, 0, 0, blankH, 1));
                    totalHeight += blankH;
                    continue;
                }

                int bandTop = band * paddedLineH;
                int scanW = w + padX * 2;
                band++;

                int minRow = paddedLineH;
                int maxRow = -1;
                int minCol = scanW;
                int maxCol = -1;
                for (int r = 0; r < paddedLineH; r++) {
                    int rowOffset = (bandTop + r) * stride;
                    for (int c = 0; c < scanW; c++) {
                        if (pixels[rowOffset + c] != 0) {
                            if (r < minRow) minRow = r;
                            if (r > maxRow) maxRow = r;
                            if (c < minCol) minCol = c;
                            if (c > maxCol) maxCol = c;
                        }
                    }
                }

                if (maxRow < minRow || maxCol < minCol) {
                    int blankH = Math.max(1, lineHeight / 2);
                    bands.add(new RasterBand(false, 0, 0, blankH, 1));
                    totalHeight += blankH;
                } else {
                    int trimmedH = maxRow - minRow + 1;
                    int trimmedW = maxCol - minCol + 1;
                    if (trimmedW > maxTrimmedWidth) {
                        maxTrimmedWidth = trimmedW;
                    }
                    bands.add(new RasterBand(true, bandTop + minRow, minCol, trimmedH, trimmedW));
                    totalHeight += trimmedH;
                }
            }

            if (rawLines.length > 1) {
                totalHeight += spaceBetween * (rawLines.length - 1);
            }
            totalHeight = Math.max(1, totalHeight);

            String[][] result = new String[totalHeight][maxTrimmedWidth];
            int destRow = 0;
            for (int i = 0; i < bands.size(); i++) {
                RasterBand b = bands.get(i);
                if (b.hasPixels) {
                    for (int r = 0; r < b.trimmedH; r++) {
                        int srcOffset = (b.srcRowStart + r) * stride + b.srcColStart;
                        String[] targetRow = result[destRow + r];
                        for (int c = 0; c < b.trimmedW; c++) {
                            if (pixels[srcOffset + c] != 0) {
                                targetRow[c] = normalBlock;
                            }
                        }
                    }
                }
                destRow += b.trimmedH;
                if (i < bands.size() - 1) {
                    destRow += spaceBetween;
                }
            }
            return result;
        }
    }

    private static String[][] combineLines(List<String[][]> lines, TextInstance textInstance, int width) {
        if (lines.isEmpty()) {
            return new String[1][1];
        }
        int safeWidth = Math.max(1, width);
        int spaceBetweenEachLine = Math.max(0, textInstance.getLineSpacing());

        int totalHeight = 0;
        for (int i = 0; i < lines.size(); i++) {
            totalHeight += lines.get(i).length;
            if (i < lines.size() - 1) {
                totalHeight += spaceBetweenEachLine;
            }
        }
        totalHeight = Math.max(1, totalHeight);

        String[][] blocks = new String[totalHeight][safeWidth];
        int currentRow = 0;
        for (int i = 0; i < lines.size(); i++) {
            String[][] line = lines.get(i);
            for (String[] row : line) {
                System.arraycopy(row, 0, blocks[currentRow], 0, Math.min(row.length, safeWidth));
                currentRow++;
            }
            if (i < lines.size() - 1) {
                currentRow += spaceBetweenEachLine;
            }
        }
        return blocks;
    }

    public static boolean areLocationsEqual(Location l1, Location l2) {
        if (l1 == null || l2 == null) {
            return false;
        }
        return Objects.equals(l1.getWorld(), l2.getWorld())
                && l1.getBlockX() == l2.getBlockX()
                && l1.getBlockY() == l2.getBlockY()
                && l1.getBlockZ() == l2.getBlockZ();
    }

    public static Location editLocation(TextInstance textInstance, Location location, double toRight, double toBottom,
                                        double toLeft, double toTop, double toFront, double toBack) {
        if (location == null || textInstance == null || textInstance.getDirection() == null) {
            return null;
        }
        return switch (textInstance.getDirection()) {
            case NORTH -> location.clone().subtract(toBack, toBottom, toRight).add(toFront, toTop, toLeft);
            case EAST -> location.clone().subtract(toLeft, toBottom, toBack).add(toRight, toTop, toFront);
            case SOUTH -> location.clone().subtract(toFront, toBottom, toLeft).add(toBack, toTop, toRight);
            case WEST -> location.clone().subtract(toRight, toBottom, toFront).add(toLeft, toTop, toBack);
        };
    }

    public static CurrentEditedText getPlayersWantedTextToEdit(Player player) {
        Map<UUID, Cuboid> allCuboids = GeneratedTextsManager.getCachedCuboids();
        if (allCuboids.isEmpty()) {
            return null;
        }

        // Pre-filter cuboids to only those in the player's current world
        String worldName = player.getWorld().getName();
        List<Map.Entry<UUID, Cuboid>> worldCuboids = new ArrayList<>();
        for (Map.Entry<UUID, Cuboid> entry : allCuboids.entrySet()) {
            if (entry.getValue().getWorldName().equals(worldName)) {
                worldCuboids.add(entry);
            }
        }
        if (worldCuboids.isEmpty()) {
            return null;
        }

        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().normalize();
        int range = PlayerSettingsManager.getPlacementRange(player.getUniqueId());
        double eyeX = eye.getX();
        double eyeY = eye.getY();
        double eyeZ = eye.getZ();
        double dirX = direction.getX();
        double dirY = direction.getY();
        double dirZ = direction.getZ();

        for (int i = 1; i <= range; i++) {
            int bx = (int) Math.floor(eyeX + dirX * i);
            int by = (int) Math.floor(eyeY + dirY * i);
            int bz = (int) Math.floor(eyeZ + dirZ * i);

            for (Map.Entry<UUID, Cuboid> entry : worldCuboids) {
                if (entry.getValue().contains(bx, by, bz)) {
                    TextInstance instance = GeneratedTextsManager.getTextInstance(entry.getKey());
                    if (instance != null) {
                        return new CurrentEditedText(player, instance);
                    }
                }
            }
        }
        return null;
    }

    private static String[][] getBlocksFromSpecificFontSize(TextInstance textInstance) {
        SpecificFontSize specificFontSize = SpecificFontSize.getClassFromFontSize(textInstance.getFontSize());
        if (specificFontSize == null) {
            return new String[1][1];
        }
        String[] linesAsNormalText = textInstance.getText().split("\\\\n", -1);

        ArrayList<String[][]> lines = new ArrayList<>(linesAsNormalText.length);
        int maxWidth = 1;
        for (String line : linesAsNormalText) {
            String[][] builtLine = getLine(textInstance, line, specificFontSize);
            if (builtLine[0].length > maxWidth) {
                maxWidth = builtLine[0].length;
            }
            lines.add(builtLine);
        }
        return combineLines(lines, textInstance, maxWidth);
    }

    private static String[][] getLine(TextInstance textInstance, String text, SpecificFontSize specificFontSize) {
        int baseHeight = Objects.requireNonNull(getLetter('a', textInstance, specificFontSize)).length;
        int height = textInstance.isUnderline() ? baseHeight + 1 : baseHeight;

        if (text == null || text.isEmpty()) {
            return new String[baseHeight][1];
        }

        int width = 0;
        char[] chars = text.toLowerCase().toCharArray();
        for (char character : chars) {
            if (character == ' ') {
                width += 3;
                continue;
            }
            String[][] letter = getLetter(character, textInstance, specificFontSize);
            if (letter != null && letter.length > 0) {
                width += (letter[0].length + 1);
            }
        }
        if (width > 0) {
            width--;
        } else {
            return new String[baseHeight][1];
        }

        String[][] line = new String[height][width];
        int currentWidth = 0;
        for (char character : chars) {
            if (character == ' ') {
                currentWidth += 3;
                continue;
            }
            String[][] letter = getLetter(character, textInstance, specificFontSize);
            if (letter == null || letter.length == 0) {
                continue;
            }
            for (int heightIndex = 0; heightIndex < letter.length; heightIndex++) {
                System.arraycopy(letter[heightIndex], 0, line[heightIndex], currentWidth, letter[0].length);
            }
            currentWidth += (letter[0].length + 1);
        }

        if (textInstance.isUnderline() && textInstance.getBlock().hasSlabAndStairs()) {
            int lowestRow = height - 1;
            String bottomSlab = textInstance.getBlock().getBottomSlab();
            for (int i = 0; i < width; i++) {
                line[lowestRow][i] = bottomSlab;
            }
        }
        return line;
    }

    public static boolean isNotTextValidForSpecificFontSize(String text) {
        if (text == null || text.isEmpty()) {
            return true;
        }
        return !text.matches("[ .,;:?!'\\\\a-zA-Z0-9]+");
    }

    private static String[][] getLetter(Character character, TextInstance textInstance, SpecificFontSize specificFontSize) {
        return switch (character) {
            case 'a' -> specificFontSize.getA(textInstance.getBlock(), textInstance.getDirection());
            case 'b' -> specificFontSize.getB(textInstance.getBlock(), textInstance.getDirection());
            case 'c' -> specificFontSize.getC(textInstance.getBlock(), textInstance.getDirection());
            case 'd' -> specificFontSize.getD(textInstance.getBlock(), textInstance.getDirection());
            case 'e' -> specificFontSize.getE(textInstance.getBlock(), textInstance.getDirection());
            case 'f' -> specificFontSize.getF(textInstance.getBlock(), textInstance.getDirection());
            case 'g' -> specificFontSize.getG(textInstance.getBlock(), textInstance.getDirection());
            case 'h' -> specificFontSize.getH(textInstance.getBlock(), textInstance.getDirection());
            case 'i' -> specificFontSize.getI(textInstance.getBlock(), textInstance.getDirection());
            case 'j' -> specificFontSize.getJ(textInstance.getBlock(), textInstance.getDirection());
            case 'k' -> specificFontSize.getK(textInstance.getBlock(), textInstance.getDirection());
            case 'l' -> specificFontSize.getL(textInstance.getBlock(), textInstance.getDirection());
            case 'm' -> specificFontSize.getM(textInstance.getBlock(), textInstance.getDirection());
            case 'n' -> specificFontSize.getN(textInstance.getBlock(), textInstance.getDirection());
            case 'o' -> specificFontSize.getO(textInstance.getBlock(), textInstance.getDirection());
            case 'p' -> specificFontSize.getP(textInstance.getBlock(), textInstance.getDirection());
            case 'q' -> specificFontSize.getQ(textInstance.getBlock(), textInstance.getDirection());
            case 'r' -> specificFontSize.getR(textInstance.getBlock(), textInstance.getDirection());
            case 's' -> specificFontSize.getS(textInstance.getBlock(), textInstance.getDirection());
            case 't' -> specificFontSize.getT(textInstance.getBlock(), textInstance.getDirection());
            case 'u' -> specificFontSize.getU(textInstance.getBlock(), textInstance.getDirection());
            case 'v' -> specificFontSize.getV(textInstance.getBlock(), textInstance.getDirection());
            case 'w' -> specificFontSize.getW(textInstance.getBlock(), textInstance.getDirection());
            case 'x' -> specificFontSize.getX(textInstance.getBlock(), textInstance.getDirection());
            case 'y' -> specificFontSize.getY(textInstance.getBlock(), textInstance.getDirection());
            case 'z' -> specificFontSize.getZ(textInstance.getBlock(), textInstance.getDirection());
            case '0' -> specificFontSize.get0(textInstance.getBlock(), textInstance.getDirection());
            case '1' -> specificFontSize.get1(textInstance.getBlock(), textInstance.getDirection());
            case '2' -> specificFontSize.get2(textInstance.getBlock(), textInstance.getDirection());
            case '3' -> specificFontSize.get3(textInstance.getBlock(), textInstance.getDirection());
            case '4' -> specificFontSize.get4(textInstance.getBlock(), textInstance.getDirection());
            case '5' -> specificFontSize.get5(textInstance.getBlock(), textInstance.getDirection());
            case '6' -> specificFontSize.get6(textInstance.getBlock(), textInstance.getDirection());
            case '7' -> specificFontSize.get7(textInstance.getBlock(), textInstance.getDirection());
            case '8' -> specificFontSize.get8(textInstance.getBlock(), textInstance.getDirection());
            case '9' -> specificFontSize.get9(textInstance.getBlock(), textInstance.getDirection());
            case '.' -> specificFontSize.getFullStop(textInstance.getBlock(), textInstance.getDirection());
            case ',' -> specificFontSize.getComma(textInstance.getBlock(), textInstance.getDirection());
            case ';' -> specificFontSize.getSemicolon(textInstance.getBlock(), textInstance.getDirection());
            case ':' -> specificFontSize.getColon(textInstance.getBlock(), textInstance.getDirection());
            case '?' -> specificFontSize.getQuestionMark(textInstance.getBlock(), textInstance.getDirection());
            case '!' -> specificFontSize.getExclamationMark(textInstance.getBlock(), textInstance.getDirection());
            case '\'' -> specificFontSize.getApostrophe(textInstance.getBlock(), textInstance.getDirection());
            case '\\' -> specificFontSize.getBackslash(textInstance.getBlock(), textInstance.getDirection());
            default -> null;
        };
    }

    private record FontKey(String name, int style, int size, boolean underline) {
    }

    private record RenderKey(String text, String fontName, int fontSize, int fontStyle,
                             boolean underline, int lineSpacing, String blockName, Direction smallFontDir) {
    }

    private record RasterBand(boolean hasPixels, int srcRowStart, int srcColStart, int trimmedH, int trimmedW) {
    }

    public record RenderedText(String[][] blocks, List<GreedyMesher.MeshRect> rects) {
    }
}
