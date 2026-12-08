package de.philw.textgenerator;

import de.philw.textgenerator.command.TextGeneratorCommand;
import de.philw.textgenerator.font.CurrentEditedText;
import de.philw.textgenerator.holder.GeneratedTextsHolder;
import de.philw.textgenerator.listener.BlockDestroyListener;
import de.philw.textgenerator.listener.LeaveListener;
import de.philw.textgenerator.listener.NoMoveWhileGenerateListener;
import de.philw.textgenerator.manager.ConfigManager;
import de.philw.textgenerator.manager.FontManager;
import de.philw.textgenerator.manager.GeneratedTextsManager;
import de.philw.textgenerator.manager.MessagesManager;
import de.philw.textgenerator.manager.PlayerSettingsManager;
import de.philw.textgenerator.ui.SearchUIListener;
import de.philw.textgenerator.ui.SettingsUIListener;
import de.philw.textgenerator.ui.value.Block;
import de.philw.textgenerator.utils.ActiveBlocksTracker;
import de.philw.textgenerator.utils.CompatUtil;
import de.philw.textgenerator.utils.GenerateUtil;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class TextGenerator extends JavaPlugin {

    private static TextGenerator INSTANCE;
    private SearchUIListener searchUIListener;
    private TextGeneratorCommand textGeneratorCommand;
    public static NamespacedKey UI_DATA_KEY;

    @Override
    public void onEnable() {
        INSTANCE = this;
        UI_DATA_KEY = new NamespacedKey(this, "ui-data");
        new Metrics(this, 19024);

        registerEventsAndCommandAndManager();
    }

    @Override
    public void onDisable() {
        if (textGeneratorCommand != null) {
            for (CurrentEditedText currentEditedText : textGeneratorCommand.getCurrentEditedTexts().values()) {
                currentEditedText.finalizeOnShutdown();
            }
            textGeneratorCommand.getCurrentEditedTexts().clear();
        }
        GeneratedTextsManager.saveSync();
        PlayerSettingsManager.saveSync();
        ActiveBlocksTracker.clearAll();
        NoMoveWhileGenerateListener.clearAll();
        GenerateUtil.clearCaches();
        CompatUtil.clearCaches();
    }

    private void registerEventsAndCommandAndManager() {
        // Initialize dynamic registries & bundled fonts first
        FontManager.setUpManager();
        Block.initialize();

        // Managers
        ConfigManager.setUpConfig();
        PlayerSettingsManager.setUpManager();
        GeneratedTextsManager.setUpManager();
        MessagesManager.setUpManager();

        // Command (standard plugin.yml registration, zero CraftServer reflection)
        textGeneratorCommand = new TextGeneratorCommand();
        PluginCommand command = getCommand("textgenerator");
        if (command != null) {
            command.setExecutor(textGeneratorCommand);
            command.setTabCompleter(textGeneratorCommand);
            command.setPermissionMessage(MessagesManager.getMessage("needPermissionForCommand", "textgenerator.use"));
        } else {
            getLogger().severe("Command 'textgenerator' missing from plugin.yml!");
        }

        // Events
        searchUIListener = new SearchUIListener();
        Bukkit.getPluginManager().registerEvents(searchUIListener, this);
        Bukkit.getPluginManager().registerEvents(new LeaveListener(), this);
        Bukkit.getPluginManager().registerEvents(new SettingsUIListener(), this);
        Bukkit.getPluginManager().registerEvents(new NoMoveWhileGenerateListener(), this);
        Bukkit.getPluginManager().registerEvents(new BlockDestroyListener(), this);

        // PlaceholderAPI hook
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new GeneratedTextsHolder().register();
        }
    }

    public static TextGenerator getInstance() {
        return INSTANCE;
    }

    public static String getMessageBeginning() {
        return "[TextGenerator] ";
    }

    public SearchUIListener getSearchUIListener() {
        return searchUIListener;
    }

    public TextGeneratorCommand getTextGeneratorCommand() {
        return textGeneratorCommand;
    }
}
