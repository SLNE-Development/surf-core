package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.util.random
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.failCommand
import org.bukkit.Bukkit

/** `/surfcore essentials tpr`: teleports to a random player on this server. */
fun teleportRandomAction() = PaperAdminAction(
    "tpr",
    CorePermissions.Essentials.TELEPORT_RANDOM_COMMAND,
    "Teleportiert zu einem zufälligen Spieler",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        val selected = Bukkit.getOnlinePlayers()
            .filter { it != player && !it.hasPermission(CorePermissions.Essentials.TELEPORT_RANDOM_BYPASS) }
            .secureRandomOrNull()
            ?: failCommand("Es wurde kein Spieler gefunden, zu dem du teleportiert werden kannst.")

        player.teleportAsync(selected.location)
        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest zu ")
            variableValue(selected.name)
            success(" teleportiert.")
        }
    }
}

private fun <T> List<T>.secureRandomOrNull(): T? =
    if (isEmpty()) null else this[random.nextInt(size)]
