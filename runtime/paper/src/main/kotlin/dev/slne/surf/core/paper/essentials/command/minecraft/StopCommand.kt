package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.Bukkit
import org.bukkit.event.player.PlayerKickEvent

/**
 * Paper has no dedicated shutdown cause: its own server stop (`PlayerList.removeAll`) disconnects
 * every player without a cause, which Paper reports as [PlayerKickEvent.Cause.UNKNOWN].
 * `RESTART_COMMAND` belongs to `/restart` and must not be used for a plain stop.
 */
internal val STOP_KICK_CAUSE = PlayerKickEvent.Cause.UNKNOWN

/** `stop` from any source; notifies `STOP_NOTIFY` holders and kicks everybody with a German message. */
fun stopCommand() = commandTree("stop") {
    withPermission(CorePermissions.Essentials.STOP_COMMAND)
    anyExecutor { executor, _ ->
        executor.sendText {
            appendSuccessPrefix()
            success("Der Server wird heruntergefahren...")
        }

        Bukkit.broadcast(buildText {
            appendSuccessPrefix()
            variableValue(executor.name)
            success(" fährt den Server herunter...")
        }, CorePermissions.Essentials.STOP_NOTIFY)

        forEachPlayer {
            it.kick(buildText {
                error("Der Server wird heruntergefahren...")
            }, STOP_KICK_CAUSE)
        }

        // Bukkit.shutdown() saves every world itself, like vanilla's stop.
        Bukkit.shutdown()
    }
}
