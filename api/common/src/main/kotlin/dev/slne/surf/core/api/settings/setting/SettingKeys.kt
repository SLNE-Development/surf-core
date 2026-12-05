package dev.slne.surf.core.api.settings.setting

import dev.slne.surf.api.core.messages.adventure.key

/**
 * Central registry of all setting keys used by the plugin.
 */
public object SettingKeys {
    // Chat
    public val CHAT_PINGS: SettingKey<Boolean> = SettingKey.ofBoolean(key("chat", "pings"), defaultValue = true)
    public val CHAT_DEATH_MESSAGES: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("chat", "death-messages"), defaultValue = true)
    public val CHAT_ADVANCEMENT_MESSAGES: SettingKey<AdvancementMessageVisibility> = SettingKey.ofEnum(
        key("chat", "advancement-messages"),
        defaultValue = AdvancementMessageVisibility.ALL
    )
    public val DIRECT_MESSAGES: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("chat", "direct-messages"), defaultValue = true)
    public val CONNECTION_MESSAGES: SettingKey<Boolean> = SettingKey.ofBoolean(
        key("chat", "connection-messages"),
        defaultValue = true
    )

    // Lobby
    public val LOBBY_SCROLL_SOUND: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("lobby", "scroll-sound"), defaultValue = false)

    // Clan
    public val CLAN_INVITES: SettingKey<Boolean> = SettingKey.ofBoolean(key("clan", "invites"), defaultValue = true)
    public val CLAN_CHAT_MESSAGES: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("clan", "chat-messages"), defaultValue = true)

    // Friends
    /** Whether the player accepts friend requests at all; enforced by the microservice. */
    public val FRIEND_REQUESTS: SettingKey<Boolean> = SettingKey.ofBoolean(key("friend", "requests"), defaultValue = true)
    public val FRIEND_REQUEST_NOTIFICATIONS: SettingKey<Boolean> = SettingKey.ofBoolean(
        key("friend", "request-notifications"),
        defaultValue = true
    )
    public val FRIEND_NOTIFICATIONS: SettingKey<Boolean> =
        SettingKey.ofBoolean(
            key("friend", "notifications"),
            defaultValue = true
        )
    public val FRIEND_SOUNDS: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("friend", "sounds"), defaultValue = true)

    /** Whether the player sees the names of their friends in bold in the tab list. */
    public val FRIEND_HIGHLIGHT_BOLD: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("friend", "highlight-bold"), defaultValue = true)

    // Nametag

    public val SHOW_NAMETAGS: SettingKey<Boolean> = SettingKey.ofBoolean(key("nametag", "show-nametags"), defaultValue = true)

    // Queue
    public val AUTO_QUEUE_AFTER_RECONNECT: SettingKey<Boolean> = SettingKey.ofBoolean(key("queue", "auto-queue-after-reconnect"), defaultValue = true)

    // Language
    /** The language of surf-core's texts; [LanguageOverride.AUTO] follows the client language. */
    public val LANGUAGE_OVERRIDE: SettingKey<LanguageOverride> = SettingKey.ofEnum(key("language", "override"), defaultValue = LanguageOverride.AUTO)
}