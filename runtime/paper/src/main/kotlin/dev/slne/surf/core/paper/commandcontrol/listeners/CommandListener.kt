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
        // the tree carries registered labels (no command slash): WorldEdit's `//wand` is `/wand`
        event.commands.removeIf { CommandGroups.label(it) !in allowed }
    }

    /**
     * Refuses commands outside the player's groups with vanilla's "unknown command" text, so a
     * hidden command looks like one that does not exist. Runs first ([EventPriority.LOWEST]) so
     * listeners that run commands themselves on a later priority never see a refused one; a
     * command another listener already refused (and answered) is left alone.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onCommandPreprocess(event: PlayerCommandPreprocessEvent) = check(event)

    /**
     * Checks again what is finally run: alias plugins may rewrite [PlayerCommandPreprocessEvent.message]
     * after [onCommandPreprocess].
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onCommandPreprocessFinal(event: PlayerCommandPreprocessEvent) = check(event)

    private fun check(event: PlayerCommandPreprocessEvent) {
        val player = event.player
        if (PaperCommandControlFeature.bypasses(player)) return
        if (event.message.commandLabel in PaperCommandControlFeature.allowedCommands(player)) return

        event.isCancelled = true
        player.sendMessage(Component.translatable("commands.help.failed", NamedTextColor.RED))
    }
}
