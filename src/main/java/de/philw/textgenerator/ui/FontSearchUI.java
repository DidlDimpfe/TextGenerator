package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.FontManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.UIUtil;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class FontSearchUI extends SearchUI<FontManager.FontOption> {

    public FontSearchUI(Player player) {
        super(ChatColor.GREEN + "Select a font", "Search a font...", player);
    }

    @Override
    protected List<FontManager.FontOption> getFilteredEntries(String query) {
        List<FontManager.FontOption> available = FontManager.getSelectableFonts();
        if (query.isEmpty()) {
            return available;
        }
        String lower = query.toLowerCase(Locale.ROOT);
        List<FontManager.FontOption> results = new ArrayList<>();
        for (FontManager.FontOption option : available) {
            if (option.fontName().toLowerCase(Locale.ROOT).contains(lower)) {
                results.add(option);
            }
        }
        return results;
    }

    @Override
    protected ItemStack buildItemStack(FontManager.FontOption option) {
        String fontName = option.fontName();
        ItemStack itemStack = UIUtil.getSkullByString(option.skullData());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + fontName);

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        String activeFont = edited != null
                ? edited.getTextInstance().getFontName()
                : PlayerSettingsManager.getFontName(uuid);

        if (Objects.equals(fontName, activeFont)) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the font of your current edited text to " + fontName
                    : "Click to change the default font to " + fontName));
        }

        String data = SearchUI.FONT_SEARCH_UI + ";" + fontName;
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
