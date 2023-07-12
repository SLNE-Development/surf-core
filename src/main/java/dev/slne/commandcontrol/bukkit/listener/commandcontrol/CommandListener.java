package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.core.instance.CoreApi;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.command.UnknownCommandEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.jetbrains.annotations.NotNull;

import java.io.File;

public class CommandListener implements Listener {
    private static final YamlConfiguration spigotConfiguration;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerCommandSend(@NotNull PlayerCommandSendEvent event) {
        final var configUtils = BukkitApi.getConfigUtils();
        final var player = event.getPlayer();

        if (player.hasPermission(configUtils.getBypassPermission())) return; // bypass perm - return

        final var allowedCommands = configUtils.getAllowedCommands(player);

        event.getCommands().removeIf(s -> !allowedCommands.contains(s)); // remove hidden commands
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerCommandPreprocess(@NotNull PlayerCommandPreprocessEvent event) {
        final var configUtils = BukkitApi.getConfigUtils();
        final var player = event.getPlayer();

        if (player.hasPermission(configUtils.getBypassPermission())) return; // bypass perm - return
        if (configUtils.getAllowedCommands(player).contains(CoreApi.getCommandLabel(event.getMessage())))
            return; // command is allowed

        event.setCancelled(true);
        Bukkit.getPluginManager().callEvent(new UnknownCommandEvent(player, event.getMessage().substring(1),
                Component.text(spigotConfiguration.getString("messages.unknown-command", "Unknown command. Type \"/help\" for help.")))); // Default message - SurfEssentials modifies it
    }

    static {
        spigotConfiguration = YamlConfiguration.loadConfiguration(new File("spigot.yml"));
    }
}