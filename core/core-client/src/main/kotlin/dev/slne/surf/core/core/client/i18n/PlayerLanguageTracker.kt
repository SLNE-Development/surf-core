package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.core.api.i18n.event.PlayerLanguageChangeEvent
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.settings.service.SettingsService
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fires [PlayerLanguageChangeEvent] when the language of a player whose settings are cached on
 * this server changes.
 *
 * A player is tracked from the moment their settings are loaded here (their language at that
 * moment is the baseline, no event) until they are dropped again. Their language changes when
 * the setting `language:override` changes (saved here or on another server, see
 * [SettingsService.applySavedSetting]) or when the platform reports a new client locale
 * ([onClientLocaleChanged]). Settings are only cached where the player is connected, so only
 * their proxy and their current server fire the event.
 *
 * While neither an override nor a client locale is known (the proxy loads the settings before
 * the client reported its locale), the language is unknown; the first known language becomes
 * the baseline without an event.
 */
object PlayerLanguageTracker {
    /** Stored for a tracked player whose language is not known yet. */
    private const val UNKNOWN = ""

    private val languages = ConcurrentHashMap<UUID, String>()
    private val connected = AtomicBoolean()

    /** The language of a player with a client locale, `null` if unknown; replaced in tests. */
    @Volatile
    internal var languageOf: (UUID, Locale?) -> String? = { uuid, locale -> SurfTranslations.knownLanguage(uuid, locale) }

    /** The locale the client of a player currently reports; replaced in tests. */
    @Volatile
    internal var clientLocaleOf: (UUID) -> Locale? = { I18nPlatform.INSTANCE.clientLocale(it) }

    /** Hands an event to the platform; replaced in tests. */
    @Volatile
    internal var dispatch: (PlayerLanguageChangeEvent) -> Unit = { I18nPlatform.INSTANCE.callLanguageChangeEvent(it) }

    /** Follows the settings of the players on this server. Called once per process; later calls do nothing. */
    fun connect() {
        if (!connected.compareAndSet(false, true)) return

        SettingsService.onPlayerSettingsLoaded(::track)
        SettingsService.onPlayerSettingsChanged { playerUuid, settingNames ->
            if (SettingKeys.LANGUAGE_OVERRIDE.name in settingNames) refresh(playerUuid)
        }
        SettingsService.onPlayerSettingsInvalidated(::forget)
    }

    /** Starts tracking [playerUuid] with their current language as baseline (no event). */
    fun track(playerUuid: UUID) {
        languages[playerUuid] = languageOf(playerUuid, clientLocaleOf(playerUuid)) ?: UNKNOWN
    }

    /** Stops tracking [playerUuid]. */
    fun forget(playerUuid: UUID) {
        languages.remove(playerUuid)
    }

    /** Whether [playerUuid] is tracked on this server. */
    fun isTracked(playerUuid: UUID): Boolean = languages.containsKey(playerUuid)

    /**
     * The client of [playerUuid] reported [locale]; passed by the platform because its own
     * accessor may still answer the previous locale at that moment.
     */
    fun onClientLocaleChanged(playerUuid: UUID, locale: Locale?) {
        refresh(playerUuid, locale)
    }

    /**
     * Recomputes the language of a tracked [playerUuid] whose client reports [clientLocale] and
     * fires [PlayerLanguageChangeEvent] if it differs from the last known one. Does nothing for
     * players that are not tracked.
     */
    fun refresh(playerUuid: UUID, clientLocale: Locale? = clientLocaleOf(playerUuid)) {
        if (!languages.containsKey(playerUuid)) return
        val current = languageOf(playerUuid, clientLocale) ?: return

        var previous: String? = null
        languages.computeIfPresent(playerUuid) { _, known ->
            if (known != UNKNOWN && known != current) previous = known
            current
        }

        val changedFrom = previous ?: return
        dispatch(PlayerLanguageChangeEvent(playerUuid, changedFrom, current))
    }
}
