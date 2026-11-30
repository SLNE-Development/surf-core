package dev.slne.surf.core.velocity.maintenance

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.join.RETRY_LATER_KEY
import dev.slne.surf.core.core.client.join.translatedDisconnectMessage
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer

/**
 * The texts of maintenance (keys `maintenance.*`), always rendered for one receiver. Texts that
 * exist for the network and for one server end in `-global` / `-server`.
 */
object MaintenanceMessages {
    /** [base] + `-global` without a server, `-server` with one. */
    fun scoped(base: String, server: String?) = if (server == null) "$base-global" else "$base-server"

    /** The disconnect message of a refused or kicked player: network or [server] maintenance. */
    fun disconnect(language: String, server: String?, justStarted: Boolean = false) = if (server == null) {
        translatedDisconnectMessage(
            language,
            "maintenance.disconnect.network-title",
            if (justStarted) "maintenance.disconnect.network-started" else "maintenance.disconnect.network",
        )
    } else {
        translatedDisconnectMessage(
            language,
            "maintenance.disconnect.server-title",
            "maintenance.disconnect.server",
            RETRY_LATER_KEY,
            "server" to server,
        )
    }

    /** [seconds] as "1 Stunde 5 Minuten 3 Sekunden" in [language]; zero parts are left out. */
    fun formatTime(language: String, seconds: Long): String {
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60

        val parts = buildList {
            if (hours > 0) add("maintenance.time.hours" to hours)
            if (minutes > 0) add("maintenance.time.minutes" to minutes)
            if (secs > 0 || (hours == 0L && minutes == 0L)) add("maintenance.time.seconds" to secs)
        }

        return parts.joinToString(" ") { (key, value) ->
            PlainTextComponentSerializer.plainText().serialize(SurfTranslations.translate(language, key, "count" to value))
        }
    }
}
