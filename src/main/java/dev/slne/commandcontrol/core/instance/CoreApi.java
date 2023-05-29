package dev.slne.commandcontrol.core.instance;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

public class CoreApi {
    private static final String RELOAD_PERMISSION = "surf.commandhide.reload";
    private static CoreInstance instance;

    /**
     * Sets the instance of the plugin
     * 
     * @param instance The instance of the plugin
     */
    public static void setInstance(CoreInstance instance) {
        CoreApi.instance = instance;
    }

    /**
     * Returns the instance of the plugin
     * 
     * @return The instance of the plugin
     */
    @Contract(pure = true)
    public static CoreInstance getInstance() {
        return instance;
    }

    public static String getCommandLabel(String cmd) {
        String[] parts = cmd.split(" ");
        if (parts[0].startsWith("/")) {
            parts[0] = parts[0].substring(1);
        }
        return parts[0].toLowerCase();
    }

    @Contract(pure = true)
    public static @NotNull String getReloadPermission(){
        return RELOAD_PERMISSION;
    }
}
