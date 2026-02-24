@file:OptIn(NmsUseWithCaution::class)

package dev.slne.surf.commandcontrol.paper.listeners

import dev.slne.surf.commandcontrol.core.config.CommandControlConfig
import dev.slne.surf.commandcontrol.paper.utils.allowedCommands
import dev.slne.surf.surfapi.bukkit.api.nms.NmsUseWithCaution
import dev.slne.surf.surfapi.bukkit.api.nms.listener.NmsServerboundPacketListener
import dev.slne.surf.surfapi.bukkit.api.nms.listener.packets.serverbound.CommandSuggestionPacket
import dev.slne.surf.surfapi.bukkit.api.packet.listener.listener.PacketListenerResult
import org.bukkit.entity.Player

object CommandSuggestionListener: NmsServerboundPacketListener<CommandSuggestionPacket> {
    override fun handleServerboundPacket(
        packet: CommandSuggestionPacket,
        player: Player
    ): PacketListenerResult {
        val config = CommandControlConfig.getConfig()

        if(!player.hasPermission(config.bypassPermission)) {
            val command = packet.command

            if(command.startsWith("/") && !command.contains(" ")) {
                if(!player.allowedCommands.contains(command)) {
                    return PacketListenerResult.CANCEL
                }
            }
        }

        return PacketListenerResult.CONTINUE
    }
}