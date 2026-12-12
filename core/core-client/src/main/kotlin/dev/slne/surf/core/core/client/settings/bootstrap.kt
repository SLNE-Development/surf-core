package dev.slne.surf.core.core.client.settings

import dev.slne.surf.core.api.settings.setting.SettingKey
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.settings.service.SettingsService

/** The settings every platform registers on startup. */
private val builtinSettings: List<SettingKey<*>> = listOf(
    SettingKeys.CHAT_PINGS,
    SettingKeys.CHAT_DEATH_MESSAGES,
    SettingKeys.CHAT_ADVANCEMENT_MESSAGES,
    SettingKeys.DIRECT_MESSAGES,
    SettingKeys.DIRECT_MESSAGE_SENDERS,
    SettingKeys.CONNECTION_MESSAGES,
    SettingKeys.LOBBY_SCROLL_SOUND,
    SettingKeys.CLAN_INVITES,
    SettingKeys.CLAN_CHAT_MESSAGES,
    SettingKeys.FRIEND_REQUESTS,
    SettingKeys.FRIEND_REQUEST_NOTIFICATIONS,
    SettingKeys.FRIEND_NOTIFICATIONS,
    SettingKeys.FRIEND_SOUNDS,
    // still read and written by older servers and API consumers, see FriendHighlightSettings
    @Suppress("DEPRECATION") SettingKeys.FRIEND_HIGHLIGHT_BOLD,
    SettingKeys.FRIEND_HIGHLIGHT_STYLE,
    SettingKeys.SHOW_NAMETAGS,
    SettingKeys.AUTO_QUEUE_AFTER_RECONNECT,
    SettingKeys.LANGUAGE_OVERRIDE,
)

/**
 * Loads the registered settings and registers the built-in ones that are missing or whose default
 * changed in the code, with one call to the microservice. Every platform runs this once on startup, before players can join.
 */
suspend fun loadSettings() {
    SettingsService.declareSettings(builtinSettings.map { it.name })
    SettingsService.refreshSettings()
    SettingsService.createSettings(builtinSettings.associate { it.name to it.serializedDefaultValue() })
}

private fun <T : Any> SettingKey<T>.serializedDefaultValue(): String = serialize(defaultValue)
