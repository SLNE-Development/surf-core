package dev.slne.commandcontrol.bukkit.command;


import dev.jorel.commandapi.CommandAPICommand;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.core.instance.CoreApi;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.server.MinecraftServer;
import org.bukkit.craftbukkit.v1_19_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Contract;

public class BukkitCommandManager {

    @Contract(pure = true)
    public BukkitCommandManager(){
    }

    public void registerCommands() {
        new CommandAPICommand("commandhide")
                .withPermission(CoreApi.getReloadPermission())
                .withSubcommand(new CommandAPICommand("reload")
                        .executes((sender, args) -> {
                            BukkitApi.reloadConfig();
                            for (Player player : sender.getServer().getOnlinePlayers()) {
                                player.recalculatePermissions();
                                MinecraftServer.getServer().getCommands().sendCommands(((CraftPlayer) player).getHandle());
                            }

                            sender.sendMessage(Component.text("Successfully reloaded", NamedTextColor.GREEN));
                        }))
                .register();
    }
}
