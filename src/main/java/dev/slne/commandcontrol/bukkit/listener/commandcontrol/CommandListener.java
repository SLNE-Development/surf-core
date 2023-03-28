package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.core.instance.CoreApi;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.command.UnknownCommandEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.jetbrains.annotations.NotNull;

public class CommandListener implements Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerCommandSend(@NotNull PlayerCommandSendEvent event){
        var configUtils = BukkitApi.getConfigUtils();
        if (event.getPlayer().hasPermission(configUtils.getBypassPermission())) return;
        var allowedCommands = configUtils.getAllowedCommands(event.getPlayer());

        event.getCommands().removeIf(s -> !allowedCommands.contains(s));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerCommandPreprocess(@NotNull PlayerCommandPreprocessEvent event) {
        var configUtils = BukkitApi.getConfigUtils();

        if (event.getPlayer().hasPermission(configUtils.getBypassPermission())) return;
        if (configUtils.getAllowedCommands(event.getPlayer()).contains(CoreApi.getCommandLabel(event.getMessage()).toLowerCase())) return;

        event.setCancelled(true);
        Bukkit.getPluginManager().callEvent(new UnknownCommandEvent(event.getPlayer(), event.getMessage().substring(1),
                Component.text("Unknown command. Type \"/help\" for help.")));
    }
}