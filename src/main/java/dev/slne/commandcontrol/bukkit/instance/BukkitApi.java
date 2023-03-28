package dev.slne.commandcontrol.bukkit.instance;

import dev.slne.commandcontrol.bukkit.BukkitMain;
import dev.slne.commandcontrol.bukkit.util.ConfigUtils;
import dev.slne.commandcontrol.core.instance.CoreApi;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

public class BukkitApi extends CoreApi {
    public static ConfigUtils getConfigUtils() {
        return BukkitInstance.getInstance().getConfigUtils();
    }

    @Contract("_ -> param1")
    @SuppressWarnings("UnusedReturnValue")
    public static ConfigUtils setConfigUtils(@NotNull ConfigUtils configUtils) {
        BukkitInstance.getInstance().setConfigUtils(configUtils);
        return configUtils;
    }

    public static void reloadConfig() {
        BukkitMain.getInstance().reloadConfig();
    }
}
