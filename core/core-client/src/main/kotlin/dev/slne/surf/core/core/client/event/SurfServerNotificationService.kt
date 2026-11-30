package dev.slne.surf.core.core.client.event

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.i18n.sendTranslated
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * Tells holders of `surf.core.servernotify` that a server starts, is online or stops; every receiver
 * in their own language (keys `event.server.*`).
 */
object SurfServerNotificationService {
    fun starting(audiences: Iterable<Audience>, serverName: String) =
        notify(audiences, "event.server.starting", startingPrefix, serverName)

    fun online(audiences: Iterable<Audience>, serverName: String) =
        notify(audiences, "event.server.online", onlinePrefix, serverName)

    fun stopping(audiences: Iterable<Audience>, serverName: String) =
        notify(audiences, "event.server.stopping", stoppingPrefix, serverName)

    private fun notify(audiences: Iterable<Audience>, key: String, prefix: Component, serverName: String) =
        audiences.forEach { it.sendTranslated(key, "prefix" to prefix, "server" to serverName) }

    private val startingPrefix = buildText {
        text("»", Colors.YELLOW)
        darkSpacer(" |")
        appendSpace()
    }

    private val onlinePrefix = buildText {
        success("»")
        darkSpacer(" |")
        appendSpace()
    }

    private val stoppingPrefix = buildText {
        error("»")
        darkSpacer(" |")
        appendSpace()
    }
}
