package dev.slne.surf.core.paper.commandcontrol.listeners

import dev.slne.surf.api.paper.api.nms.listener.NmsServerboundPacketListener
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.listener.packets.serverbound.CommandSuggestionPacket
import dev.slne.surf.api.paper.packet.listener.listener.PacketListenerResult
import dev.slne.surf.core.core.common.commandcontrol.CommandGroups
import dev.slne.surf.core.paper.commandcontrol.PaperCommandControlFeature
import org.bukkit.entity.Player

/**
 * Answers no tab completion for commands outside the player's groups, whether the request starts
 * with `/` or not (the server answers both), and none for the root (see
 * [CommandGroups.suggestionAllowed]).
 */
@OptIn(NmsUseWithCaution::class)
object CommandSuggestionListener : NmsServerboundPacketListener<CommandSuggestionPacket> {
    override fun handleServerboundPacket(packet: CommandSuggestionPacket, player: Player): PacketListenerResult {
        if (PaperCommandControlFeature.bypasses(player)) return PacketListenerResult.CONTINUE

        val allowed = PaperCommandControlFeature.allowedCommands(player)
        return if (CommandGroups.suggestionAllowed(packet.command, allowed)) {
            PacketListenerResult.CONTINUE
        } else {
            PacketListenerResult.CANCEL
        }
    }
}
