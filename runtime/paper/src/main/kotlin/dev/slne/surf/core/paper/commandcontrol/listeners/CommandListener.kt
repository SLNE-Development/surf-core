package dev.slne.surf.core.paper.commandcontrol.listeners

import dev.slne.surf.core.core.common.commandcontrol.config.CommandControlConfig
import dev.slne.surf.core.core.common.commandcontrol.utils.commandLabel
import dev.slne.surf.core.paper.commandcontrol.utils.allowedCommands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerCommandSendEvent

object CommandListener : Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    fun onCommand(event: PlayerCommandSendEvent) {
        val player = event.player
        val config = CommandControlConfig.getConfig()

        if (player.hasPermission(config.bypassPermission)) {
            return
        }

        val allowedCommands = player.allowedCommands
        event.commands.retainAll(allowedCommands)
    }

    @EventHandler
    fun onCommandPreprocess(event: PlayerCommandPreprocessEvent) {
        val player = event.player
        val config = CommandControlConfig.getConfig()

        if (player.hasPermission(config.bypassPermission)) {
            return
        }

        val command = event.message.commandLabel
        val allowedCommands = player.allowedCommands

        if (command in allowedCommands) {
            return
        }

        event.isCancelled = true
        player.sendMessage(
            Component.translatable("commands.help.failed").color(TextColor.fromHexString("#FF5555"))
        )
    }
}