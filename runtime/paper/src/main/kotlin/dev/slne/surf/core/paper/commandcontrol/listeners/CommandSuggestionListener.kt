package dev.slne.surf.core.paper.commandcontrol.listeners

import dev.slne.surf.api.paper.api.nms.listener.NmsServerboundPacketListener
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.listener.packets.serverbound.CommandSuggestionPacket
import dev.slne.surf.api.paper.packet.listener.listener.PacketListenerResult
import dev.slne.surf.core.core.common.commandcontrol.commandLabel
import dev.slne.surf.core.paper.commandcontrol.PaperCommandControlFeature
import org.bukkit.entity.Player

/** Answers no tab completion for arguments of commands outside the player's groups. */
@OptIn(NmsUseWithCaution::class)
object CommandSuggestionListener : NmsServerboundPacketListener<CommandSuggestionPacket> {
    override fun handleServerboundPacket(packet: CommandSuggestionPacket, player: Player): PacketListenerResult {
        val command = packet.command
        if (!command.startsWith("/") || PaperCommandControlFeature.bypasses(player)) {
            return PacketListenerResult.CONTINUE
        }
        // While the label is still being typed the client completes it from the (filtered) tree.
        if (!command.contains(' ')) return PacketListenerResult.CONTINUE

        return if (command.commandLabel in PaperCommandControlFeature.allowedCommands(player)) {
            PacketListenerResult.CONTINUE
        } else {
            PacketListenerResult.CANCEL
        }
    }
}
