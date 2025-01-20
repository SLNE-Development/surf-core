package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.surf.surfapi.bukkit.api.nms.listener.NmsServerboundPacketListener;
import dev.slne.surf.surfapi.bukkit.api.nms.listener.packets.serverbound.CommandSuggestionPacket;
import dev.slne.surf.surfapi.bukkit.api.packet.listener.listener.PacketListenerResult;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class CommandSuggestionListener implements
    NmsServerboundPacketListener<CommandSuggestionPacket> {

  public static final CommandSuggestionListener INSTANCE = new CommandSuggestionListener();

  private CommandSuggestionListener() {
  }

  @NotNull
  @Override
  public PacketListenerResult handleServerboundPacket(@NotNull CommandSuggestionPacket packet,
      Player player) {

    if (!player.hasPermission(BukkitApi.getConfigUtils().getBypassPermission())) {
      final String command = packet.getCommand();

      if (command.startsWith("/") && !command.contains(
          " ")) { // check if a suggestion is for root commands
        if (!BukkitApi.getConfigUtils().getAllowedCommands(player)
            .contains(command)) { // command isn´t allowed
          return PacketListenerResult.CANCEL;
        }
      }
    }

    return PacketListenerResult.CONTINUE;
  }

  @NotNull
  @Override
  public Class<? super CommandSuggestionPacket> getPacketClass() {
    return CommandSuggestionPacket.class;
  }
}
