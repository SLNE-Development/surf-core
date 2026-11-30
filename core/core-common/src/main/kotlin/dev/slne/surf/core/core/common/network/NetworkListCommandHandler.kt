package dev.slne.surf.core.core.common.network

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.util.appendCorePrefix
import net.kyori.adventure.audience.Audience

object NetworkListCommandHandler {
    /** Lists the players online in the network that [viewer] may see, grouped by server and proxy. */
    fun send(audience: Audience, viewer: PlayerViewer) {
        val players = PlayerSessionService.sessions
            .filter { SurfCoreApi.canSee(viewer, SurfPlayer(it.uuid)) }
            .sortedBy { it.name.lowercase() }
        if (players.isEmpty()) {
            audience.sendText {
                appendCorePrefix()
                error("Es sind derzeit keine Spieler im Netzwerk online.")
            }
            return
        }

        val serverGroups = players.mapNotNull { player ->
            player.currentServerName?.let { it to player }
        }.groupBy({ it.first }, { it.second })
        val proxyGroups = players.mapNotNull { player ->
            player.currentProxyName?.let { it to player }
        }.groupBy({ it.first }, { it.second })

        audience.sendText {
            appendCorePrefix()
            info("Es sind derzeit ")
            variableValue(players.size)
            info(" Spieler auf dem Netzwerk online:\n")

            (serverGroups.entries + proxyGroups.entries).forEach { (server, list) ->
                spacer("- ")
                variableValue(server)
                info(" (")
                variableValue(list.size)
                info("): ")
                variableValue(list.joinToString(", ") { it.name })
                info("\n")
            }
        }
    }
}
