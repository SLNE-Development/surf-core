package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTabComplete;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import org.bukkit.entity.Player;

public class CommandSuggestionsS2CPacketListener extends PacketListenerAbstract {
    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.TAB_COMPLETE) return;
        final var packet = new WrapperPlayClientTabComplete(event);
        final String command = packet.getText();

        if (command.startsWith("/") && !command.contains(" ")) { // check if suggestion is for root commands
            if (!BukkitApi.getConfigUtils().getAllowedCommands(((Player) event.getPlayer())).contains(command)){ // command isn´t allowed
                event.setCancelled(true);
            }
        }
    }
}
