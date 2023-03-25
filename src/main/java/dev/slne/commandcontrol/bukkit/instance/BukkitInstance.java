package dev.slne.commandcontrol.bukkit.instance;

import dev.slne.commandcontrol.bukkit.listener.BukkitListenerManager;
import dev.slne.commandcontrol.core.instance.CoreInstance;

public class BukkitInstance extends CoreInstance {

    private BukkitListenerManager listenerManager;

    @Override
    public void onLoad() {
        super.onLoad();

        listenerManager = new BukkitListenerManager();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        listenerManager.registerListeners();
    }

    @Override
    public void onDisable() {
        super.onDisable();

        listenerManager.unregisterListeners();
    }

    /**
     * Returns the {@link BukkitListenerManager}
     * 
     * @return the {@link BukkitListenerManager}
     */
    public BukkitListenerManager getListenerManager() {
        return listenerManager;
    }
}
