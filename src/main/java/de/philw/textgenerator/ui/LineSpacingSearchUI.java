package de.philw.textgenerator.ui;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.value.LineSpacing;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.UIUtil;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class LineSpacingSearchUI extends SearchUI<LineSpacing> {

    public LineSpacingSearchUI(Player player) {
        super(ChatColor.GREEN + "Select a line spacing", "Search a line spacing...", player);
    }

    @Override
    protected List<LineSpacing> getFilteredEntries(String query) {
        LineSpacing[] all = LineSpacing.values();
        if (query.isEmpty()) {
            return Arrays.asList(all);
        }
        String upper = query.toUpperCase(Locale.ROOT);
        List<LineSpacing> results = new ArrayList<>();
        for (LineSpacing lineSpacing : all) {
            for (String keyword : lineSpacing.getSearchKeywords()) {
                if (keyword.contains(upper)) {
                    results.add(lineSpacing);
                    break;
                }
            }
        }
        return results;
    }

    @Override
    protected ItemStack buildItemStack(LineSpacing lineSpacing) {
        int lineSpacingNumber = lineSpacing.getNumber();
        ItemStack itemStack = UIUtil.getSkullByString(lineSpacing.getSkullData());
        ItemMeta itemMeta = Objects.requireNonNull(itemStack.getItemMeta());
        itemMeta.setDisplayName(ChatColor.GREEN + String.valueOf(lineSpacingNumber));

        CurrentEditedText edited = TextGenerator.getInstance().getTextGeneratorCommand().getCurrentEditedTexts().get(uuid);
        int activeSpacing = edited != null
                ? edited.getTextInstance().getLineSpacing()
                : PlayerSettingsManager.getLineSpacing(uuid);

        if (lineSpacingNumber == activeSpacing) {
            itemMeta.setLore(UIUtil.getLore(ChatColor.RED, "You have already assigned this value"));
            CompatUtil.applySelectionGlint(itemMeta);
        } else {
            itemMeta.setLore(UIUtil.getLore(ChatColor.YELLOW, edited != null
                    ? "Click to change the line spacing of your current edited text to " + lineSpacingNumber
                    : "Click to change the default line spacing to " + lineSpacingNumber));
        }

        String data = SearchUI.LINE_SPACING_SEARCH_UI + ";" + lineSpacingNumber;
        itemMeta.getPersistentDataContainer().set(TextGenerator.UI_DATA_KEY, PersistentDataType.STRING, data);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }
}
