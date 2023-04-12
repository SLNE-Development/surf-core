package dev.slne.commandcontrol.bukkit.listener;

import dev.slne.commandcontrol.bukkit.listener.commandcontrol.CommandListener;
import dev.slne.commandcontrol.bukkit.listener.commandcontrol.TabCompleteListener;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import dev.slne.commandcontrol.bukkit.BukkitMain;

public class BukkitListenerManager {

    /**
     * Registers all plugin {@link org.bukkit.event.Listener}s
     */
    public void registerListeners() {
        PluginManager pluginManager = Bukkit.getPluginManager();
        JavaPlugin plugin = BukkitMain.getInstance();

        pluginManager.registerEvents(new CommandListener(), plugin);
        pluginManager.registerEvents(new TabCompleteListener(), plugin);
    }

    /**
     * Unregisters all {@link org.bukkit.event.Listener}s
     */
    public void unregisterListeners() {
        HandlerList.unregisterAll(BukkitMain.getInstance());
    }

}
