package dev.slne.surf.core.core.client.network

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.transfer.TransferMessages
import dev.slne.surf.core.core.common.player.PlayerSessionService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import net.kyori.adventure.audience.Audience

/** The player commands `/hub` and `/whereami` of Paper and Minestom. */
object HubCommands {
    private val berlinZone = ZoneId.of("Europe/Berlin")

    /** How long one lobby may take to accept the player before the next one is tried. */
    private val HUB_ATTEMPT_TIMEOUT = 8.seconds

    /** How long `/hub` tries in total. */
    private val HUB_TOTAL_TIMEOUT = 20.seconds

    /**
     * Sends [player] (who is [audience]) to the lobby server with the fewest players that accepts
     * them. On a standalone server it only says that this needs a proxy.
     */
    suspend fun sendToHub(audience: Audience, player: SurfPlayer) {
        if (SurfCoreApi.isStandalone) {
            audience.sendTranslated(TransferMessages.NO_PROXY_MESSAGE_KEY)
            return
        }

        audience.sendTranslated("hub.hub.connecting")
        val playerCounts = PlayerSessionService.countsByServer()
        // Only alive (heartbeat) and running lobbies: a crashed lobby has 0 players and would come first.
        val servers = SurfCoreApi.getServerByCategory("lobby")
            .filter { it.state == SurfServerState.RUNNING }
            .sortedBy { playerCounts.getInt(it.name) }

        val sent = withTimeoutOrNull(HUB_TOTAL_TIMEOUT) {
            servers.any { server ->
                withTimeoutOrNull(HUB_ATTEMPT_TIMEOUT) { player.send(server) }?.isSuccessful() == true
            }
        } == true
        audience.sendTranslated(if (sent) "hub.hub.success" else "hub.hub.no-server")
    }

    /** Tells [audience] (the player [uuid] named [username]) on which server and proxy they are. */
    fun whereAmI(audience: Audience, uuid: UUID, username: String) {
        val session = PlayerSessionService.find(uuid)
        if (session == null) {
            audience.sendTranslated("hub.whereami.no-data")
            return
        }

        val language = audience.language()
        val now = System.currentTimeMillis()
        val pattern = SurfTranslations.translator.raw("hub.whereami.time-pattern", language)
        val time = DateTimeFormatter.ofPattern(pattern).withZone(berlinZone).format(Instant.ofEpochMilli(now))
        val unknown = SurfTranslations.translator.raw("common.server.unknown", language)

        audience.sendTranslated(
            "hub.whereami.location",
            "player" to buildText {
                variableValue(username)
                hoverEvent(buildText { variableValue(uuid.toString()) })
                clickCopiesToClipboard(uuid.toString())
            },
            "time" to buildText {
                spacer("($time)")
                clickCopiesToClipboard(now.toString())
            },
            "server" to (session.currentServerName ?: unknown),
            "proxy" to (session.currentProxyName ?: unknown),
        )
    }
}
