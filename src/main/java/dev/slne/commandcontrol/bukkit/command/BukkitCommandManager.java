package dev.slne.commandcontrol.bukkit.command;


import dev.jorel.commandapi.CommandAPI;
import dev.jorel.commandapi.CommandAPICommand;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.core.instance.CoreApi;
import dev.slne.surf.surfapi.core.api.messages.Colors;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Contract;

public class BukkitCommandManager {

  @Contract(pure = true)
  public BukkitCommandManager() {
  }

  public void registerCommands() {
    new CommandAPICommand("commandhide")
        .withPermission(CoreApi.getReloadPermission())
        .withSubcommand(new CommandAPICommand("reload")
            .executes((sender, args) -> {
              BukkitApi.reloadConfig();
              for (final Player player : sender.getServer().getOnlinePlayers()) {
                player.recalculatePermissions();
                CommandAPI.updateRequirements(player);
              }

              sender.sendMessage(Colors.PREFIX
                  .append(Component.text("Die Konfiguration wurde neu geladen.", Colors.SUCCESS)));
            }))
        .register();
  }
}
