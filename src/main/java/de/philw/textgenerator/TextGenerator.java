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
import de.philw.textgenerator.utils.ModrinthUpdateChecker;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Display;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class TextGenerator extends JavaPlugin {

    private static TextGenerator INSTANCE;
    private SearchUIListener searchUIListener;
    private TextGeneratorCommand textGeneratorCommand;
    private ModrinthUpdateChecker updateChecker;
    public static NamespacedKey UI_DATA_KEY;
    public static NamespacedKey HOLOGRAM_KEY;

    @Override
    public void onEnable() {
        INSTANCE = this;
        UI_DATA_KEY = new NamespacedKey(this, "ui-data");
        HOLOGRAM_KEY = new NamespacedKey(this, "preview-hologram");
        new Metrics(this, 19024);

        registerEventsAndCommandAndManager();
    }

    @Override
    public void onDisable() {
        if (updateChecker != null) {
            updateChecker.stop();
            updateChecker = null;
        }
        if (textGeneratorCommand != null) {
            for (CurrentEditedText currentEditedText : textGeneratorCommand.getCurrentEditedTexts().values()) {
                currentEditedText.finalizeOnShutdown();
            }
            textGeneratorCommand.getCurrentEditedTexts().clear();
        }
        // Safety sweep: remove any lingering preview hologram entities (BlockDisplay + TextDisplay)
        for (World world : Bukkit.getWorlds()) {
            for (Display display : world.getEntitiesByClass(Display.class)) {
                if (display.getPersistentDataContainer().has(HOLOGRAM_KEY, PersistentDataType.BYTE)) {
                    display.remove();
                }
            }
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

        // Async Modrinth update checker
        if (ConfigManager.isUpdateCheckerEnabled()) {
            updateChecker = new ModrinthUpdateChecker(this);
            Bukkit.getPluginManager().registerEvents(updateChecker, this);
            updateChecker.start();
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
