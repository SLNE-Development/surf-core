package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.bukkit.util.ConfigUtils;
import dev.slne.commandcontrol.core.instance.CoreApi;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.jetbrains.annotations.NotNull;

public class CommandListener implements Listener {

  @EventHandler(priority = EventPriority.MONITOR)
  public void onPlayerCommandSend(@NotNull PlayerCommandSendEvent event) {
    final ConfigUtils configUtils = BukkitApi.getConfigUtils();
    final Player player = event.getPlayer();

    if (player.hasPermission(configUtils.getBypassPermission())) {
      return; // bypass perm - return
    }

    final List<String> allowedCommands = configUtils.getAllowedCommands(player);

    event.getCommands().removeIf(s -> !allowedCommands.contains(s)); // remove hidden commands
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onPlayerCommandPreprocess(@NotNull PlayerCommandPreprocessEvent event) {
    final ConfigUtils configUtils = BukkitApi.getConfigUtils();
    final Player player = event.getPlayer();

    if (player.hasPermission(configUtils.getBypassPermission())) {
      return; // bypass perm - return
    }

    final String command = event.getMessage();
    if (configUtils.getAllowedCommands(player).contains(CoreApi.getCommandLabel(command))) {
      return; // command is allowed
    }

    event.setCancelled(true);
    player.sendMessage(getUnknownCommandComponent());
  }

  private Component getUnknownCommandComponent() {
    return Component.translatable("commands.help.failed").color(TextColor.fromHexString("#FF5555"));
  }
}