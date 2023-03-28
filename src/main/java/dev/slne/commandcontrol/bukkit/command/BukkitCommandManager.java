package dev.slne.commandcontrol.bukkit.command;


import dev.jorel.commandapi.CommandAPICommand;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.bukkit.util.ConfigUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public class BukkitCommandManager {

    @Contract(pure = true)
    public BukkitCommandManager(){
    }


    @SuppressWarnings("unused")
    public void registerCommand(@NotNull String name, @NotNull Consumer<CommandAPICommand> command) {
        command.andThen(CommandAPICommand::register)
                .accept(new CommandAPICommand(name));
    }


    public void registerCommands() {
        new CommandAPICommand("commandhide")
                .withPermission("surf.commandcontrol.reload")
                .withSubcommand(new CommandAPICommand("reload")
                        .executes((sender, args) -> {
                            BukkitApi.reloadConfig();
                            BukkitApi.setConfigUtils(new ConfigUtils());
                            Bukkit.getOnlinePlayers().forEach(player ->
                                    Bukkit.getPluginManager().callEvent(new PlayerCommandSendEvent(player, Bukkit.getCommandMap().getKnownCommands().keySet())));
                            sender.sendMessage(Component.text("Successfully reloaded", NamedTextColor.GREEN));
                        }))
                .register();
    }
}
