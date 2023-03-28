package dev.slne.commandcontrol.bukkit;

import org.bukkit.plugin.java.JavaPlugin;

import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.bootstrap.PluginProviderContext;
import org.jetbrains.annotations.NotNull;

@SuppressWarnings({"UnstableApiUsage", "unused"})
public class BukkitBootstrapper implements PluginBootstrap {

    @Override
    public void bootstrap(@NotNull PluginProviderContext context) {

    }

    @Override
    public @NotNull JavaPlugin createPlugin(@NotNull PluginProviderContext context) {
        return new BukkitMain();
    }

}
