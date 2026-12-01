package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.util.util.broadcastTranslated
import org.bukkit.Bukkit
import org.bukkit.event.player.PlayerKickEvent

/**
 * Paper has no dedicated shutdown cause: its own server stop (`PlayerList.removeAll`) disconnects
 * every player without a cause, which Paper reports as [PlayerKickEvent.Cause.UNKNOWN].
 * `RESTART_COMMAND` belongs to `/restart` and must not be used for a plain stop.
 */
internal val STOP_KICK_CAUSE = PlayerKickEvent.Cause.UNKNOWN

/** `stop` from any source; notifies `STOP_NOTIFY` holders and kicks everybody in their language. */
fun stopCommand() = commandTree("stop") {
    withPermission(CorePermissions.Essentials.STOP_COMMAND)
    anyExecutor { executor, _ ->
        executor.sendTranslated("essentials.stop.stopping")

        broadcastTranslated(
            "essentials.stop.notify",
            "player" to executor.name,
            permission = CorePermissions.Essentials.STOP_NOTIFY,
        )

        forEachPlayer {
            it.kick(it.translate("essentials.stop.kick"), STOP_KICK_CAUSE)
        }

        // Bukkit.shutdown() saves every world itself, like vanilla's stop.
        Bukkit.shutdown()
    }
}
