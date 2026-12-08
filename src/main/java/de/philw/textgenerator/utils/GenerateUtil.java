package de.philw.textgenerator.utils;

import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.font.specificFontSize.SpecificFontSize;
import de.philw.textgenerator.manager.FontManager;
import de.philw.textgenerator.manager.GeneratedTextsManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GenerateUtil {

    private static final Map<String, BlockData> BLOCK_DATA_CACHE = new ConcurrentHashMap<>();

    private GenerateUtil() {
    }

    public static BlockData parseBlockData(String blockDataString) {
        if (blockDataString == null) {
            return null;
        }
        return BLOCK_DATA_CACHE.computeIfAbsent(blockDataString, Bukkit::createBlockData);
    }

    public static void clearCaches() {
        BLOCK_DATA_CACHE.clear();
    }

    public static ArrayList<BufferedImage> stringToBufferedImages(TextInstance textInstance) {
        String text = textInstance.getText();
        boolean underline = textInstance.isUnderline();
        String fontName = FontManager.resolveRenderableFontName(textInstance.getFontName());
        int fontStyle = textInstance.getFontStyle();
        int fontSize = textInstance.getFontSize();

        String[] lines = text.split("\\\\n", -1);

        Map<TextAttribute, Object> fontAttributes = new HashMap<>();
        if (underline) {
            fontAttributes.put(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON);
        }
        Font font = new Font(fontName, fontStyle, fontSize).deriveFont(fontAttributes);

        BufferedImage measureImg = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        FontMetrics fontMetrics;
        int lineHeight;
        int ascent;
        Graphics2D measureGraphics = measureImg.createGraphics();
        try {
            measureGraphics.setFont(font);
            fontMetrics = measureGraphics.getFontMetrics();
            lineHeight = Math.max(1, fontMetrics.getHeight());
            ascent = fontMetrics.getAscent();
        } finally {
            measureGraphics.dispose();
        }

        ArrayList<BufferedImage> linesAsBufferedImages = new ArrayList<>(lines.length);
        for (String line : lines) {
            int width = fontMetrics.stringWidth(line);
            if (width <= 0) {
                // Keep empty lines safe without throwing IllegalArgumentException on 0-width BufferedImage
                BufferedImage blank = new BufferedImage(1, Math.max(1, fontSize / 2), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = blank.createGraphics();
                try {
                    g.setColor(Color.WHITE);
                    g.fillRect(0, 0, blank.getWidth(), blank.getHeight());
                } finally {
                    g.dispose();
                }
                linesAsBufferedImages.add(blank);
                continue;
            }

            BufferedImage letters = new BufferedImage(width, lineHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = letters.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, width, lineHeight);
                g.setFont(font);
                g.setColor(Color.BLACK);
                g.drawString(line, 0, ascent);
            } finally {
                g.dispose();
            }
            linesAsBufferedImages.add(letters);
        }

        return linesAsBufferedImages;
    }

    public static String[][] getBlocks(TextInstance textInstance) {
        if (textInstance.getFontSize() < 9) {
            return getBlocksFromSpecificFontSize(textInstance);
        }

        ArrayList<BufferedImage> linesAsBufferedImages = stringToBufferedImages(textInstance);
        ArrayList<String[][]> lines = new ArrayList<>(linesAsBufferedImages.size());
        String normalBlock = textInstance.getBlock().getNormalBlock();

        int maxWidth = 1;
        for (BufferedImage bufferedImage : linesAsBufferedImages) {
            int imgHeight = bufferedImage.getHeight();
            int imgWidth = bufferedImage.getWidth();
            String[][] rawLine = new String[imgHeight][imgWidth];
            for (int y = 0; y < imgHeight; y++) {
                for (int x = 0; x < imgWidth; x++) {
                    rawLine[y][x] = bufferedImage.getRGB(x, y) != -1 ? normalBlock : null;
                }
            }
            String[][] trimmed = trimGrid(rawLine);
            if (trimmed[0].length > maxWidth) {
                maxWidth = trimmed[0].length;
            }
            lines.add(trimmed);
        }

        return combineLines(lines, textInstance, maxWidth);
    }

    /**
     * Single-pass O(W*H) bounding-box trim of empty border rows and columns.
     * Replaces repeated per-row/per-column array copies and safely handles all-empty lines.
     */
    private static String[][] trimGrid(String[][] grid) {
        if (grid.length == 0 || grid[0].length == 0) {
            return new String[1][1];
        }
        int height = grid.length;
        int width = grid[0].length;

        int minRow = height;
        int maxRow = -1;
        int minCol = width;
        int maxCol = -1;

        for (int r = 0; r < height; r++) {
            String[] row = grid[r];
            for (int c = 0; c < width; c++) {
                if (row[c] != null) {
                    if (r < minRow) minRow = r;
                    if (r > maxRow) maxRow = r;
                    if (c < minCol) minCol = c;
                    if (c > maxCol) maxCol = c;
                }
            }
        }

        if (maxRow < minRow || maxCol < minCol) {
            // Blank/whitespace-only line: preserve vertical spacer safely
            return new String[Math.max(1, height / 2)][1];
        }

        int newHeight = maxRow - minRow + 1;
        int newWidth = maxCol - minCol + 1;
        String[][] result = new String[newHeight][newWidth];
        for (int r = 0; r < newHeight; r++) {
            System.arraycopy(grid[minRow + r], minCol, result[r], 0, newWidth);
        }
        return result;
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
        Map<UUID, Cuboid> cuboids = GeneratedTextsManager.getCachedCuboids();
        if (cuboids.isEmpty()) {
            return null;
        }

        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().normalize();
        int range = PlayerSettingsManager.getPlacementRange(player.getUniqueId());

        for (int i = 1; i <= range; i++) {
            double px = eye.getX() + direction.getX() * i;
            double py = eye.getY() + direction.getY() * i;
            double pz = eye.getZ() + direction.getZ() * i;
            int bx = (int) Math.floor(px);
            int by = (int) Math.floor(py);
            int bz = (int) Math.floor(pz);

            for (Map.Entry<UUID, Cuboid> entry : cuboids.entrySet()) {
                Cuboid cuboid = entry.getValue();
                if (cuboid.getWorldName().equals(player.getWorld().getName()) && cuboid.contains(bx, by, bz)) {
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

    // Currently allowed a-z 0-9 .,;:?!'\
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
}
