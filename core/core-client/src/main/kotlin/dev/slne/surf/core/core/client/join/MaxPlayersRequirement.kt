package dev.slne.surf.core.core.client.join

import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component

/**
 * The `max-players` join gate of a backend: refuses players while the server is full, except
 * holders of [CorePermissions.Player.BYPASS_MAX_PLAYERS]. Replaces the platforms' own full-server
 * checks (Paper's `PlayerServerFullCheckEvent`, Minestom's `AsyncPlayerCountEvent`), which always
 * allow now.
 */
class MaxPlayersRequirement(
    private val onlinePlayers: () -> Int,
    private val maxPlayers: () -> Int,
) : JoinRequirement {
    override suspend fun check(attempt: JoinAttempt): Component? {
        val max = maxPlayers()
        if (max <= 0 || onlinePlayers() < max) {
            return null
        }

        if (attempt.hasPermission(CorePermissions.Player.BYPASS_MAX_PLAYERS)) {
            return null
        }

        return serverFull
    }

    companion object {
        const val ID = "max-players"

        val serverFull = buildText {
            appendDisconnectMessage("DER SERVER IST VOLL", {
                variableValue("Alle Plätze auf diesem Server sind belegt.")
            }, {
                append(CommonComponents.RETRY_LATER_FOOTER)
            })
        }
    }
}
