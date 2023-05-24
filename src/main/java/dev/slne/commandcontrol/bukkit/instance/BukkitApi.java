package dev.slne.commandcontrol.bukkit.instance;

import dev.slne.commandcontrol.bukkit.BukkitMain;
import dev.slne.commandcontrol.bukkit.listener.BukkitListenerManager;
import dev.slne.commandcontrol.bukkit.util.ConfigUtils;
import dev.slne.commandcontrol.core.instance.CoreApi;

public class BukkitApi extends CoreApi {
    public static ConfigUtils getConfigUtils() {
        return BukkitInstance.getInstance().getConfigUtils();
    }

    public static void reloadConfigUtils() {
        BukkitInstance.getInstance().getConfigUtils().reload();
    }

    public static void reloadConfig() {
        BukkitMain.getInstance().reloadConfig();
        reloadConfigUtils();
    }

    public static BukkitInstance getBukkitInstance() {
        return BukkitInstance.getInstance();
    }

    public static BukkitListenerManager getListenerManager() {
        return getBukkitInstance().getListenerManager();
    }
}
