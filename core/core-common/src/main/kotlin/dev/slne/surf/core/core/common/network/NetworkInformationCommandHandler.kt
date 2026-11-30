package dev.slne.surf.core.core.common.network

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.util.appendCorePrefix
import dev.slne.surf.core.core.common.util.formatDateTime
import net.kyori.adventure.audience.Audience

object NetworkInformationCommandHandler {
    fun sendNetworkInformation(audience: Audience) = audience.sendText {
        appendCorePrefix()
        info("Derzeit sind ")
        variableValue(PlayerSessionService.sessions.size)
        info(" Spieler verteilt auf ")
        variableValue(SurfServerService.servers.size)
        info(" Server online.")
    }

    /**
     * Shows what the network knows about [target]. While [target] is online and visible to
     * [viewer], this includes their current server, proxy and address; otherwise those are shown
     * as unknown, like for an offline player.
     */
    suspend fun sendPlayerInformation(audience: Audience, viewer: PlayerViewer, target: SurfPlayer) {
        val session = PlayerSessionService.find(target.uuid)
            ?.takeIf { SurfCoreApi.canSee(viewer, target) }
        val name = session?.name ?: target.lastKnownNameOrUuid()
        val firstSeen = session?.firstSeen ?: target.firstSeen()
        val lastIp = session?.ipAddress ?: target.ipHistory().getLatestIpAddress()?.hostAddress

        audience.sendText {
            appendNewline()
            darkSpacer("» | ")
            variableValue(name)
            appendNewline(2)
            darkSpacer("» | ")
            variableKey("Erstes mal gesehen:")
            appendNewline()
            darkSpacer("» | ")
            variableValue(firstSeen?.formatDateTime() ?: "/")
            appendNewline(2)
            darkSpacer("» | ")
            variableKey("Aktueller Server:")
            appendNewline()
            darkSpacer("» | ")
            variableValue(session?.currentServerName ?: "Unbekannt")
            appendNewline(2)
            darkSpacer("» | ")
            variableKey("Aktueller Proxy:")
            appendNewline()
            darkSpacer("» | ")
            variableValue(session?.currentProxyName ?: "Unbekannt")
            appendNewline(2)
            darkSpacer("» | ")
            variableKey("Letzte Ip-Adresse:")
            appendNewline()
            darkSpacer("» | ")
            variableValue(lastIp ?: "Unbekannt")
        }
    }

    fun sendServerInformation(audience: Audience, server: CommonSurfServer) = audience.sendText {
        appendNewline()
        darkSpacer("» | ")
        variableValue(server.name)
        appendNewline(2)
        darkSpacer("» | ")
        variableKey("Kategorie: ")
        variableValue(server.category)
        appendNewline()
        darkSpacer("» | ")
        variableKey("Status: ")
        variableValue(server.state.toString())
        appendNewline()
        darkSpacer("» | ")
        variableKey("Spieler: ")
        variableValue("${server.getPlayerCount()}/${server.maxPlayers}")
    }
}
