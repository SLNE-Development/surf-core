package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.translate
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.command.RemoteConsoleCommandSender
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.command.UnknownCommandEvent

object UnknownCommandListener : Listener {
    // HIGHEST: the last priority that may change the event (MONITOR is for observing only).
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onUnknownCommand(event: UnknownCommandEvent) {
        if (event.sender is ConsoleCommandSender || event.sender is RemoteConsoleCommandSender) {
            return
        }

        if (event.message() == null) {
            return
        }

        event.message(
            event.sender.translate(
                "essentials.listener.unknown-command",
                "unknown" to Component.translatable("command.unknown.command", Colors.ERROR),
                "command" to event.commandLine,
                "here" to Component.translatable("command.context.here", Colors.ERROR),
            ).clickEvent(ClickEvent.suggestCommand("/${event.commandLine}"))
        )
    }
}
