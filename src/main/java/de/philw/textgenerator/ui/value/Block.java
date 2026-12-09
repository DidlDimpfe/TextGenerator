package de.philw.textgenerator.ui.value;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Dynamic cross-version block registry discovered from the running server's Material enum.
 * Automatically supports all blocks from Minecraft 1.19.4 through 1.21.x and 26.1+ and pairs
 * them with their matching slab and stair variants for small Minecraft-specific font sizes.
 */
public final class Block {

    private static final List<String> EXCLUDED_EXACT = Arrays.asList(
            "BARRIER", "BEDROCK", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
            "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW", "LIGHT", "MOVING_PISTON", "PISTON_HEAD",
            "SPAWNER", "TRIAL_SPAWNER", "VAULT", "END_PORTAL_FRAME", "REINFORCED_DEEPSLATE",
            "BUDDING_AMETHYST", "DRAGON_EGG", "FARMLAND", "DIRT_PATH", "CACTUS", "CHORUS_PLANT",
            "CHORUS_FLOWER", "POWDER_SNOW", "POINTED_DRIPSTONE", "FROSTED_ICE", "SCULK_SHRIEKER",
            "SCULK_SENSOR", "CALIBRATED_SCULK_SENSOR", "SUSPICIOUS_SAND", "SUSPICIOUS_GRAVEL",
            "CRAFTER", "FURNACE", "BLAST_FURNACE", "SMOKER", "DISPENSER", "DROPPER", "OBSERVER",
            "PISTON", "STICKY_PISTON", "CRAFTING_TABLE", "ENCHANTING_TABLE", "CARTOGRAPHY_TABLE",
            "FLETCHING_TABLE", "SMITHING_TABLE", "LOOM", "STONECUTTER", "GRINDSTONE", "LECTERN",
            "COMPOSTER", "CAULDRON", "BREWING_STAND", "HOPPER", "CHEST", "TRAPPED_CHEST",
            "ENDER_CHEST", "BARREL", "JUKEBOX", "NOTE_BLOCK", "BEACON", "CONDUIT", "RESPAWN_ANCHOR",
            "LODESTONE", "BELL", "CAMPFIRE", "SOUL_CAMPFIRE", "DAYLIGHT_DETECTOR", "ENCHANTED_BOOK",
            "DECORATED_POT", "CHISELED_BOOKSHELF"
    );

    private static final List<String> EXCLUDED_SUFFIXES = Arrays.asList(
            "_SLAB", "_STAIRS", "_WALL", "_FENCE", "_FENCE_GATE", "_DOOR", "_TRAPDOOR",
            "_BUTTON", "_PRESSURE_PLATE", "_SIGN", "_HANGING_SIGN", "_BANNER", "_BED",
            "_CARPET", "_PANE", "_SHULKER_BOX", "_CANDLE", "_CORAL", "_CORAL_FAN",
            "_HEAD", "_SKULL", "_ANVIL", "_SAPLING", "_SEED", "_SEEDS", "_RAIL",
            "_TORCH", "_LANTERN", "_FLOWER", "_TULIP", "_MUSHROOM", "_VINE", "_VINES",
            "_AMETHYST_BUD", "_CLUSTER", "_CAKE", "_EGG", "_POT"
    );

    private static final List<String> EXCLUDED_PREFIXES = Arrays.asList(
            "LEGACY_", "INFESTED_", "POTTED_", "WAXED_WEATHERED_COPPER_DOOR", "WAXED_COPPER_DOOR"
    );

    private static volatile Map<String, Block> REGISTRY = Collections.emptyMap();
    private static volatile Block[] ALL_BLOCKS = new Block[0];

    private final Material material;
    private final String name;
    private final String display;
    private final String normalBlockString;
    private final List<String> slabAndStairsID;
    private volatile BlockData cachedBlockData;

    private Block(Material material, List<String> slabAndStairsID) {
        this.material = material;
        this.name = material.name();
        this.display = formatDisplayName(this.name);
        this.normalBlockString = "minecraft:" + this.name.toLowerCase(Locale.ROOT);
        this.slabAndStairsID = slabAndStairsID == null ? null : Collections.unmodifiableList(slabAndStairsID);
    }

    public static synchronized void initialize() {
        List<Block> discovered = new ArrayList<>();
        for (Material mat : Material.values()) {
            if (!isEligibleMaterial(mat)) {
                continue;
            }
            List<String> slabStairs = findSlabAndStairs(mat);
            discovered.add(new Block(mat, slabStairs));
        }

        // Sort alphabetically by display name for predictable browsing/searching
        discovered.sort(Comparator.comparing(Block::getDisplay));

        Map<String, Block> map = new LinkedHashMap<>(discovered.size() * 2);
        for (Block block : discovered) {
            map.put(block.name(), block);
        }

        // Also allow Bedrock & Reinforced Deepslate if referenced by legacy configs/saves
        ensureFallbackBlock(map, "QUARTZ_BLOCK");

        REGISTRY = Collections.unmodifiableMap(map);
        ALL_BLOCKS = map.values().toArray(new Block[0]);
    }

    private static void ensureInitialized() {
        if (ALL_BLOCKS.length == 0) {
            initialize();
        }
    }

    private static void ensureFallbackBlock(Map<String, Block> map, String materialName) {
        if (map.containsKey(materialName)) {
            return;
        }
        Material mat = Material.matchMaterial(materialName);
        if (mat != null && mat.isBlock()) {
            map.put(mat.name(), new Block(mat, findSlabAndStairs(mat)));
        }
    }

    private static boolean isEligibleMaterial(Material mat) {
        if (!mat.isBlock() || !mat.isItem() || mat.isAir() || !mat.isSolid()) {
            return false;
        }
        String name = mat.name();
        for (String prefix : EXCLUDED_PREFIXES) {
            if (name.startsWith(prefix)) {
                return false;
            }
        }
        if (EXCLUDED_EXACT.contains(name)) {
            return false;
        }
        for (String suffix : EXCLUDED_SUFFIXES) {
            if (name.endsWith(suffix) && !name.equals("SEA_LANTERN") && !name.equals("JACK_O_LANTERN")) {
                return false;
            }
        }
        if (mat.isOccluding()) {
            return true;
        }
        // Include popular non-occluding full cubes (glass, ice, leaves, lights, slime/honey, redstone, tnt)
        return name.equals("GLASS")
                || name.endsWith("_STAINED_GLASS")
                || name.equals("TINTED_GLASS")
                || name.equals("ICE")
                || name.equals("PACKED_ICE")
                || name.equals("BLUE_ICE")
                || name.equals("GLOWSTONE")
                || name.equals("SEA_LANTERN")
                || name.equals("JACK_O_LANTERN")
                || name.equals("SHROOMLIGHT")
                || name.equals("REDSTONE_LAMP")
                || name.equals("REDSTONE_BLOCK")
                || name.equals("TNT")
                || name.equals("SLIME_BLOCK")
                || name.equals("HONEY_BLOCK")
                || name.endsWith("_LEAVES")
                || name.endsWith("_FROGLIGHT")
                || name.equals("MANGROVE_ROOTS")
                || name.endsWith("COPPER_GRATE")
                || name.endsWith("COPPER_BULB");
    }

    private static List<String> findSlabAndStairs(Material mat) {
        String name = mat.name();
        List<String> candidates = new ArrayList<>(4);
        candidates.add(name);
        if (name.endsWith("_PLANKS")) {
            candidates.add(name.substring(0, name.length() - "_PLANKS".length()));
        }
        if (name.endsWith("_BLOCK")) {
            candidates.add(name.substring(0, name.length() - "_BLOCK".length()));
        }
        if (name.endsWith("S")) {
            candidates.add(name.substring(0, name.length() - 1));
        }

        for (String base : candidates) {
            Material slab = Material.matchMaterial(base + "_SLAB");
            Material stairs = Material.matchMaterial(base + "_STAIRS");
            if (slab != null && slab.isBlock() && stairs != null && stairs.isBlock()) {
                return Arrays.asList(
                        slab.name().toLowerCase(Locale.ROOT),
                        stairs.name().toLowerCase(Locale.ROOT)
                );
            }
        }
        return null;
    }

    private static String formatDisplayName(String enumName) {
        String[] words = enumName.split("_");
        StringBuilder sb = new StringBuilder(enumName.length());
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (word.isEmpty()) {
                continue;
            }
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                sb.append(word.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.toString();
    }

    public static Block[] values() {
        ensureInitialized();
        return ALL_BLOCKS;
    }

    public static Block fromName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return null;
        }
        ensureInitialized();
        String normalized = rawName.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("MINECRAFT:")) {
            normalized = normalized.substring("MINECRAFT:".length());
        }
        Block block = REGISTRY.get(normalized);
        if (block != null) {
            return block;
        }
        // Allow loading legacy saved texts whose block wasn't in the curated GUI list (e.g. BEDROCK)
        Material mat = Material.matchMaterial(normalized);
        if (mat != null && mat.isBlock() && !mat.isAir()) {
            return new Block(mat, findSlabAndStairs(mat));
        }
        return null;
    }

    public static Block valueOf(String rawName) {
        Block block = fromName(rawName);
        if (block == null) {
            throw new IllegalArgumentException("Unknown block: " + rawName);
        }
        return block;
    }

    public static Block getDefaultBlock() {
        ensureInitialized();
        Block quartz = REGISTRY.get("QUARTZ_BLOCK");
        if (quartz != null) {
            return quartz;
        }
        return ALL_BLOCKS.length > 0 ? ALL_BLOCKS[0] : new Block(Material.STONE, findSlabAndStairs(Material.STONE));
    }

    public String name() {
        return name;
    }

    public Material getMaterial() {
        return material;
    }

    public String getDisplay() {
        return display;
    }

    public List<String> getSlabAndStairsID() {
        return slabAndStairsID;
    }

    public boolean hasSlabAndStairs() {
        return slabAndStairsID != null && slabAndStairsID.size() >= 2;
    }

    /**
     * Returns true for translucent/cutout blocks (glass, stained glass, ice, slime, honey, leaves, copper grate)
     * that suffer from vanilla BlockDisplay/TextDisplay depth-buffer occlusion.
     */
    public static boolean isTranslucentBlockData(String blockDataString) {
        if (blockDataString == null) {
            return false;
        }
        return blockDataString.contains("glass")
                || blockDataString.endsWith(":ice")
                || blockDataString.contains("slime_block")
                || blockDataString.contains("honey_block")
                || blockDataString.contains("leaves")
                || blockDataString.contains("copper_grate")
                || blockDataString.contains("mangrove_roots");
    }

    public String getNormalBlock() {
        return normalBlockString;
    }

    public BlockData getNormalBlockData() {
        BlockData data = cachedBlockData;
        if (data == null) {
            data = material.createBlockData();
            cachedBlockData = data;
        }
        return data;
    }

    public String getBottomSlab() {
        return "minecraft:" + getSlabAndStairsID().get(0) + "[type=bottom,waterlogged=false]";
    }

    /**
     * Kept for backward compatibility with legacy callers.
     */
    public String getBottomSlap() {
        return getBottomSlab();
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Block block)) return false;
        return material == block.material;
    }

    @Override
    public int hashCode() {
        return Objects.hash(material);
    }
}
