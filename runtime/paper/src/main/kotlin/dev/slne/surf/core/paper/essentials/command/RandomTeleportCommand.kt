package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.util.random
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.vanish.util.maySee
import org.bukkit.Bukkit

/** `/surfcore essentials tpr`: teleports to a random player on this server the sender may see. */
fun teleportRandomAction() = PaperAdminAction(
    "tpr",
    CorePermissions.Essentials.TELEPORT_RANDOM_COMMAND,
    "essentials.admin.help.tpr",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        val selected = Bukkit.getOnlinePlayers()
            .filter { it != player && !it.hasPermission(CorePermissions.Essentials.TELEPORT_RANDOM_BYPASS) }
            .filter { player.maySee(it.uniqueId) }
            .secureRandomOrNull()
            ?: sender.failTranslated("essentials.tpr.no-player")

        // The location of the selected player is read on their own thread.
        selected.runOwned { player.teleportAsync(it.location) }
        player.sendTranslated("essentials.tpr.teleported", "player" to selected.name)
    }
}

private fun <T> List<T>.secureRandomOrNull(): T? =
    if (isEmpty()) null else this[random.nextInt(size)]
