package dev.slne.surf.core.paper.commandcontrol.listeners

import dev.slne.surf.core.core.common.commandcontrol.CommandGroups
import dev.slne.surf.core.core.common.commandcontrol.commandLabel
import dev.slne.surf.core.paper.commandcontrol.PaperCommandControlFeature
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerCommandSendEvent

object CommandListener : Listener {
    /** Hides every command outside the player's groups from the command tree sent to them. */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onCommandSend(event: PlayerCommandSendEvent) {
        val player = event.player
        if (PaperCommandControlFeature.bypasses(player)) return

        val allowed = PaperCommandControlFeature.allowedCommands(player)
        event.commands.removeIf { CommandGroups.normalize(it) !in allowed }
    }

    /**
     * Refuses commands outside the player's groups with vanilla's "unknown command" text, so a
     * hidden command looks like one that does not exist.
     */
    @EventHandler
    fun onCommandPreprocess(event: PlayerCommandPreprocessEvent) {
        val player = event.player
        if (PaperCommandControlFeature.bypasses(player)) return
        if (event.message.commandLabel in PaperCommandControlFeature.allowedCommands(player)) return

        event.isCancelled = true
        player.sendMessage(Component.translatable("commands.help.failed", NamedTextColor.RED))
    }
}
