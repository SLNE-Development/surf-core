package dev.slne.surf.core.paper.commandcontrol.listeners

import dev.slne.surf.api.paper.api.nms.listener.NmsServerboundPacketListener
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.listener.packets.serverbound.CommandSuggestionPacket
import dev.slne.surf.api.paper.packet.listener.listener.PacketListenerResult
import dev.slne.surf.core.core.common.commandcontrol.config.CommandControlConfig
import dev.slne.surf.core.paper.commandcontrol.utils.allowedCommands
import org.bukkit.entity.Player

@OptIn(NmsUseWithCaution::class)
object CommandSuggestionListener : NmsServerboundPacketListener<CommandSuggestionPacket> {
    override fun handleServerboundPacket(
        packet: CommandSuggestionPacket,
        player: Player
    ): PacketListenerResult {
        val config = CommandControlConfig.getConfig()

        if (!player.hasPermission(config.bypassPermission)) {
            val command = packet.command

            if (command.startsWith("/") && !command.contains(" ")) {
                if (!player.allowedCommands.contains(command)) {
                    return PacketListenerResult.CANCEL
                }
            }
        }

        return PacketListenerResult.CONTINUE
    }
}