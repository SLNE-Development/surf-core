package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTabComplete;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import org.bukkit.entity.Player;

/**
 * Not working properly
 */
public class CommandSuggestionsS2CPacketListener extends PacketListenerAbstract {
    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.TAB_COMPLETE) return;

        Player player = (Player) event.getPlayer();
        if (player.hasPermission(BukkitApi.getConfigUtils().getBypassPermission())) return;

        final var packet = new WrapperPlayClientTabComplete(event);
        final String command = packet.getText();
        System.out.println("command: " + command);
        player.sendMessage("command: " + command);

        if (command.startsWith("/") && !command.contains(" ")) { // check if suggestion is for root commands
            player.sendMessage("root command");
            System.out.println("root command");
            if (!BukkitApi.getConfigUtils().getAllowedCommands(player).contains(command)) { // command isn´t allowed
                player.sendMessage("command not allowed");
                System.out.println("command not allowed");
                packet.setText(""); // set text to "/" to prevent sending suggestions
                //event.setCancelled(true);
            }
        }
    }
}
