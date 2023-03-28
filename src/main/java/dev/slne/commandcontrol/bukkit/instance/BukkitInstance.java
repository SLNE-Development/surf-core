package dev.slne.commandcontrol.bukkit.instance;

import dev.jorel.commandapi.CommandAPI;
import dev.jorel.commandapi.CommandAPIConfig;
import dev.slne.commandcontrol.bukkit.BukkitMain;
import dev.slne.commandcontrol.bukkit.command.BukkitCommandManager;
import dev.slne.commandcontrol.bukkit.listener.BukkitListenerManager;
import dev.slne.commandcontrol.bukkit.util.ConfigUtils;
import dev.slne.commandcontrol.core.instance.CoreInstance;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

public class BukkitInstance extends CoreInstance {

    private BukkitListenerManager listenerManager;
    private BukkitCommandManager commandManager;
    private static BukkitInstance instance;
    private ConfigUtils configUtils;

    @Override
    @SuppressWarnings("UnstableApiUsage")
    public void onLoad() {
        super.onLoad();
        instance = this;

        CommandAPI.onLoad(new CommandAPIConfig().verboseOutput(true));
        BukkitMain.getInstance().saveDefaultConfig();

        configUtils = new ConfigUtils();
        listenerManager = new BukkitListenerManager();
        commandManager = new BukkitCommandManager();

        Bukkit.getPluginManager().addPermissions(configUtils.getAllPermissions());
    }

    @Override
    public void onEnable() {
        super.onEnable();
        CommandAPI.onEnable(BukkitMain.getInstance());

        commandManager.registerCommands();
        listenerManager.registerListeners();
    }

    @Override
    public void onDisable() {
        super.onDisable();

        CommandAPI.onDisable();
        BukkitMain.getInstance().reloadConfig();
        listenerManager.unregisterListeners();
    }

    /**
     * Returns the {@link BukkitListenerManager}
     * 
     * @return the {@link BukkitListenerManager}
     */
    @SuppressWarnings("unused")
    public BukkitListenerManager getListenerManager() {
        return listenerManager;
    }

    @Contract(pure = true)
    public static BukkitInstance getInstance() {
        return instance;
    }

    public static @NotNull FileConfiguration getConfig(){
        return BukkitMain.getInstance().getConfig();
    }

    public ConfigUtils getConfigUtils(){
        return configUtils;
    }

    public void setConfigUtils(@NotNull ConfigUtils configUtils){
        this.configUtils = configUtils;
    }
}
