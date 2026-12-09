package de.philw.textgenerator.holder;

import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.manager.GeneratedTextsManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class GeneratedTextsHolder extends PlaceholderExpansion {

    @Override
    public @NotNull String getIdentifier() {
        return "textgeneratorGeneratedTexts";
    }

    @Override
    public @NotNull String getAuthor() {
        List<String> authors = TextGenerator.getInstance().getDescription().getAuthors();
        return authors.isEmpty() ? "DidlDimpfe" : authors.get(0);
    }

    @Override
    public @NotNull String getVersion() {
        return TextGenerator.getInstance().getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        List<String> texts = GeneratedTextsManager.getAllTextStrings();
        String prefix = ChatColor.GREEN + "Generated texts: " + ChatColor.GRAY;
        if (texts.isEmpty()) {
            return prefix + "You haven't generated any texts yet";
        }
        return prefix + String.join("; ", texts);
    }
}
