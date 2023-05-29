package dev.slne.commandcontrol.bukkit.instance;

import com.github.retrooper.packetevents.PacketEvents;
import dev.jorel.commandapi.CommandAPI;
import dev.jorel.commandapi.CommandAPIBukkitConfig;
import dev.slne.commandcontrol.bukkit.BukkitMain;
import dev.slne.commandcontrol.bukkit.command.BukkitCommandManager;
import dev.slne.commandcontrol.bukkit.listener.BukkitListenerManager;
import dev.slne.commandcontrol.bukkit.listener.commandcontrol.CommandSuggestionsS2CPacketListener;
import dev.slne.commandcontrol.bukkit.util.ConfigUtils;
import dev.slne.commandcontrol.core.instance.CoreInstance;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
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

        // PacketEvents
        PacketEvents.setAPI(SpigotPacketEventsBuilder.build(BukkitMain.getInstance()));
        PacketEvents.getAPI().load();

        // CommandAPI
        CommandAPI.onLoad(new CommandAPIBukkitConfig(BukkitMain.getInstance()));

        // Config
        BukkitMain.getInstance().saveDefaultConfig();

        // Utils
        configUtils = new ConfigUtils();
        listenerManager = new BukkitListenerManager();
        commandManager = new BukkitCommandManager();

        // Permissions
        Bukkit.getPluginManager().addPermissions(configUtils.getAllPermissions());
    }

    @Override
    public void onEnable() {
        super.onEnable();

        // PacketEvents
        PacketEvents.getAPI().init();

        // CommandAPI
        CommandAPI.onEnable();

        //new CommandSuggestionsS2CPacketListener();
        PacketEvents.getAPI().getEventManager().registerListener(new CommandSuggestionsS2CPacketListener());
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
        return BukkitMain.getFileConfig();
    }

    public ConfigUtils getConfigUtils(){
        return configUtils;
    }

}
