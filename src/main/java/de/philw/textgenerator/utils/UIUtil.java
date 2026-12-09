package de.philw.textgenerator.utils;

import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class UIUtil {

    private UIUtil() {
    }

    public static ItemStack getSkullByString(String textureValue) {
        return CompatUtil.createTexturedSkull(textureValue);
    }

    public static boolean isPageValid(int itemCount, int page, int spaces) {
        if (page <= 0 || spaces <= 0) return false;
        int lowerBound = (page - 1) * spaces;
        return itemCount > lowerBound;
    }

    public static boolean isPageValid(List<?> items, int page, int spaces) {
        return isPageValid(items == null ? 0 : items.size(), page, spaces);
    }

    public static int getMaxPage(int itemCount, int spaces) {
        if (itemCount <= 0 || spaces <= 0) {
            return 1;
        }
        return (itemCount + spaces - 1) / spaces;
    }

    public static int getMaxPage(List<?> items, int spaces) {
        return getMaxPage(items == null ? 0 : items.size(), spaces);
    }

    public static List<ItemStack> getPageItems(List<ItemStack> itemStacks, int page, int spaces) {
        int lowerBound = (page - 1) * spaces;
        int upperBound = Math.min(page * spaces, itemStacks.size());
        if (lowerBound < 0 || lowerBound >= itemStacks.size()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(itemStacks.subList(lowerBound, upperBound));
    }

    public static List<String> getLore(ChatColor chatColor, String lore) {
        if (lore == null || lore.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> realLore = new ArrayList<>();
        String[] words = lore.split(" ");
        int lineCount = (words.length + 3) / 4;
        String[] lines = new String[lineCount];
        Arrays.fill(lines, String.valueOf(chatColor));

        for (int i = 0; i < words.length; i++) {
            int lineFromWord = i / 4;
            lines[lineFromWord] = lines[lineFromWord] + (i % 4 == 0 ? "" : " ") + words[i];
        }

        Collections.addAll(realLore, lines);
        return realLore;
    }
}
