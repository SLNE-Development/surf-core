package dev.slne.surf.core.core.common.network

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.common.util.appendCorePrefix
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import net.kyori.adventure.audience.Audience

object LastSeenCommandHandler {
    private val berlinZone = ZoneId.of("Europe/Berlin")
    private val dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(berlinZone)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(berlinZone)

    /**
     * Tells [audience] when [player] was last seen. A player [viewer] may not see (vanished) is
     * answered like an offline player.
     */
    suspend fun send(audience: Audience, viewer: PlayerViewer, player: SurfPlayer?) {
        if (player == null) {
            audience.sendText {
                appendCorePrefix()
                error("Der Spieler wurde nicht gefunden.")
            }
            return
        }
        val name = player.lastKnownName() ?: player.uuid.toString()
        if (player.isOnline && SurfCoreApi.canSee(viewer, player)) {
            audience.sendText {
                appendCorePrefix()
                success("Der Spieler ")
                variableValue(name)
                success(" ist aktuell online.")
            }
            return
        }
        val lastSeen = player.lastSeen()
        if (lastSeen == null) {
            audience.sendText {
                appendCorePrefix()
                error("Der Spieler wurde noch nie auf dem Netzwerk gesehen.")
            }
            return
        }
        audience.sendText {
            appendCorePrefix()
            info("Der Spieler ")
            variableValue(name)
            info(" wurde zuletzt am ")
            variableValue(lastSeen.format(dateFormatter))
            info(" um ")
            variableValue(lastSeen.format(timeFormatter))
            info(" gesehen.")
        }
    }
}
