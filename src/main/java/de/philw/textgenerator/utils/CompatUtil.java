package de.philw.textgenerator.utils;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cross-version compatibility helpers covering Minecraft 1.19.4 through 1.21.x and 26.1+.
 */
public final class CompatUtil {

    private static final Particle DUST_PARTICLE = resolveDustParticle();
    private static final Enchantment GLINT_ENCHANTMENT = resolveGlintEnchantment();
    private static final Method SET_GLINT_OVERRIDE_METHOD = resolveGlintOverrideMethod();
    private static final Map<String, ItemStack> SKULL_CACHE = new ConcurrentHashMap<>();

    private CompatUtil() {
    }

    private static Particle resolveDustParticle() {
        // 1.20.5+ renamed Particle.REDSTONE to Particle.DUST
        try {
            return Particle.valueOf("DUST");
        } catch (IllegalArgumentException ignored) {
            return Particle.valueOf("REDSTONE");
        }
    }

    private static Enchantment resolveGlintEnchantment() {
        // Works on 1.19.4 through 26.1+ without referencing deprecated/removed enum constants
        Enchantment power = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("power"));
        if (power != null) {
            return power;
        }
        Enchantment unbreaking = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("unbreaking"));
        if (unbreaking != null) {
            return unbreaking;
        }
        for (Enchantment enchantment : Registry.ENCHANTMENT) {
            return enchantment;
        }
        return null;
    }

    private static Method resolveGlintOverrideMethod() {
        // Available on 1.20.5+; avoids adding dummy enchantments on modern servers
        try {
            return ItemMeta.class.getMethod("setEnchantmentGlintOverride", Boolean.class);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    public static void spawnLimeDustParticle(Player player, Location location) {
        if (DUST_PARTICLE == null || location == null) {
            return;
        }
        player.spawnParticle(DUST_PARTICLE, location, 1, 0, 0, 0, 0,
                new Particle.DustOptions(Color.LIME, 1.0F));
    }

    public static void applySelectionGlint(ItemMeta meta) {
        if (meta == null) {
            return;
        }
        if (SET_GLINT_OVERRIDE_METHOD != null) {
            try {
                SET_GLINT_OVERRIDE_METHOD.invoke(meta, Boolean.TRUE);
                return;
            } catch (Exception ignored) {
                // Fall back to hidden enchantment
            }
        }
        if (GLINT_ENCHANTMENT != null) {
            meta.addEnchant(GLINT_ENCHANTMENT, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
    }

    public static ItemStack createTexturedSkull(String textureValue) {
        if (textureValue == null || textureValue.isEmpty()) {
            return new ItemStack(Material.PLAYER_HEAD);
        }
        ItemStack cached = SKULL_CACHE.computeIfAbsent(textureValue, CompatUtil::buildSkullUncached);
        return cached.clone();
    }

    private static ItemStack buildSkullUncached(String textureValue) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta rawMeta = skull.getItemMeta();
        if (!(rawMeta instanceof SkullMeta skullMeta)) {
            return skull;
        }

        UUID deterministicId = UUID.nameUUIDFromBytes(textureValue.getBytes(StandardCharsets.UTF_8));
        PlayerProfile profile = Bukkit.createPlayerProfile(deterministicId, "TGHead");
        PlayerTextures textures = profile.getTextures();

        URL skinUrl = extractTextureUrl(textureValue);
        if (skinUrl != null) {
            textures.setSkin(skinUrl);
            profile.setTextures(textures);
            skullMeta.setOwnerProfile(profile);
            skull.setItemMeta(skullMeta);
        }
        return skull;
    }

    private static URL extractTextureUrl(String value) {
        try {
            String decoded = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
            int marker = decoded.indexOf("\"url\":\"");
            if (marker >= 0) {
                int start = marker + "\"url\":\"".length();
                int end = decoded.indexOf('"', start);
                if (end > start) {
                    return URI.create(decoded.substring(start, end)).toURL();
                }
            }
        } catch (Exception ignored) {
            // Try direct URL below
        }
        try {
            return URI.create(value).toURL();
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean isWithinWorldHeight(World world, int y) {
        if (world == null) {
            return false;
        }
        return y >= world.getMinHeight() && y < world.getMaxHeight();
    }

    public static void clearCaches() {
        SKULL_CACHE.clear();
    }
}
