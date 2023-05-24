package dev.slne.commandcontrol.bukkit.command;


import dev.jorel.commandapi.CommandAPICommand;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.jetbrains.annotations.Contract;

public class BukkitCommandManager {

    @Contract(pure = true)
    public BukkitCommandManager(){
    }

    public void registerCommands() {
        new CommandAPICommand("commandhide")
                .withPermission("surf.commandcontrol.reload")
                .withSubcommand(new CommandAPICommand("reload") // TODO: fix it
                        .executes((sender, args) -> {
                            BukkitApi.reloadConfig();
                            BukkitApi.getListenerManager().unregisterListeners();
                            BukkitApi.getListenerManager().registerListeners();
                            Bukkit.getOnlinePlayers().forEach(player ->
                                    Bukkit.getPluginManager().callEvent(new PlayerCommandSendEvent(player, Bukkit.getCommandMap().getKnownCommands().keySet())));
                            sender.sendMessage(Component.text("Successfully reloaded", NamedTextColor.GREEN));
                        }))
                .register();
    }
}
