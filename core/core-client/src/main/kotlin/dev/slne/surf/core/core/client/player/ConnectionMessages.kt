package dev.slne.surf.core.core.client.player

import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component

/**
 * The shutdown screens of the core (this server or the proxy shutting down), rendered in a
 * language with surf-api's disconnect layout. The titles are plain texts, the bodies translated
 * messages (keys `core.shutdown.*`, `core.proxy.*`). The login screens (player data, connection,
 * unofficial domain) are [dev.slne.surf.core.core.client.connection.ConnectionKickMessages].
 */
object ConnectionMessages {

    /**
     * A disconnect screen in [language] titled [titleKey] with the text of [bodyKey] and
     * [placeholders]; with the Discord link below it when [discordLink], otherwise marked as an
     * issue when [issue].
     */
    fun disconnect(
        language: String,
        titleKey: String,
        bodyKey: String,
        vararg placeholders: Pair<String, Any?>,
        discordLink: Boolean = false,
        issue: Boolean = false,
    ): Component {
        val title = SurfTranslations.translator.raw(titleKey, language)
        val body = SurfTranslations.translate(language, bodyKey, *placeholders)

        return if (discordLink) {
            CommonComponents.renderDisconnectMessage(SurfComponentBuilder(), title, { append(body) }, { appendDiscordLink() })
        } else {
            CommonComponents.renderDisconnectMessage(SurfComponentBuilder(), title, { append(body) }, issue = issue)
        }
    }

    /** This server is shutting down, optionally for [reason]. */
    fun serverShutdown(language: String, reason: Component?): Component =
        if (reason == null) {
            disconnect(language, "core.shutdown.title", "core.shutdown.body", discordLink = true)
        } else {
            disconnect(language, "core.shutdown.title", "core.shutdown.body-reason", "reason" to reason, discordLink = true)
        }
}
