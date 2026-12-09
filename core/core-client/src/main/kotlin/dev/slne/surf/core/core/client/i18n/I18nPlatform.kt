package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.i18n.event.PlayerLanguageChangeEvent
import java.util.*

/**
 * What the translations need from the platform. Every platform contributes exactly one
 * implementation through `ServiceLoader`.
 */
interface I18nPlatform {
    /**
     * The locale the client of the player identified by [uuid] reports (its language setting),
     * `null` if they are not connected to this server.
     */
    fun clientLocale(uuid: UUID): Locale?

    /**
     * Fires [event] where listeners expect it (see [PlayerLanguageChangeEvent]); called from any
     * thread.
     */
    fun callLanguageChangeEvent(event: PlayerLanguageChangeEvent)

    companion object {
        val INSTANCE get() = platform
    }
}

private val platform = requiredService<I18nPlatform>()
