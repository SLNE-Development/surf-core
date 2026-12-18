package dev.slne.surf.core.api.settings.setting

import dev.slne.surf.api.core.messages.adventure.key

/**
 * Central registry of all setting keys used by the plugin.
 */
object SettingKeys {
    // Chat
    val CHAT_PINGS = SettingKey.ofBoolean(key("chat", "pings"), defaultValue = true)
    val CHAT_DEATH_MESSAGES =
        SettingKey.ofBoolean(key("chat", "death-messages"), defaultValue = true)
    val CHAT_ADVANCEMENT_MESSAGES = SettingKey.ofEnum(
        key("chat", "advancement-messages"),
        defaultValue = AdvancementMessageVisibility.ALL
    )
    /** Whether the player accepts private messages at all; [DIRECT_MESSAGE_SENDERS] narrows down from whom. */
    val DIRECT_MESSAGES =
        SettingKey.ofBoolean(key("chat", "direct-messages"), defaultValue = true)

    /** From whom the player accepts private messages while [DIRECT_MESSAGES] is on. */
    val DIRECT_MESSAGE_SENDERS =
        SettingKey.ofEnum(key("chat", "direct-message-senders"), defaultValue = DirectMessageSenders.EVERYONE)
    val CONNECTION_MESSAGES = SettingKey.ofBoolean(
        key("chat", "connection-messages"),
        defaultValue = true
    )

    // Lobby
    val LOBBY_SCROLL_SOUND =
        SettingKey.ofBoolean(key("lobby", "scroll-sound"), defaultValue = false)

    // Clan
    val CLAN_INVITES = SettingKey.ofBoolean(key("clan", "invites"), defaultValue = true)
    val CLAN_CHAT_MESSAGES =
        SettingKey.ofBoolean(key("clan", "chat-messages"), defaultValue = true)

    // Friends
    /** Whether the player accepts friend requests at all; enforced by the microservice. */
    val FRIEND_REQUESTS = SettingKey.ofBoolean(key("friend", "requests"), defaultValue = true)
    val FRIEND_REQUEST_NOTIFICATIONS = SettingKey.ofBoolean(
        key("friend", "request-notifications"),
        defaultValue = true
    )
    val FRIEND_NOTIFICATIONS =
        SettingKey.ofBoolean(
            key("friend", "notifications"),
            defaultValue = true
        )
    val FRIEND_SOUNDS =
        SettingKey.ofBoolean(key("friend", "sounds"), defaultValue = true)

    /**
     * Whether the player sees the names of their friends highlighted in the tab list at all.
     *
     * Kept in step with [FRIEND_HIGHLIGHT_STYLE]: it is `false` exactly when the style is
     * [FriendHighlightStyle.NONE]. Saving `false` turns the highlighting off, saving `true` turns
     * it back on (in bold if no other style was chosen).
     */
    @Deprecated(
        "Friends can be highlighted in several styles now; read and save FRIEND_HIGHLIGHT_STYLE instead.",
        ReplaceWith("FRIEND_HIGHLIGHT_STYLE"),
    )
    val FRIEND_HIGHLIGHT_BOLD =
        SettingKey.ofBoolean(key("friend", "highlight-bold"), defaultValue = true)

    /** How the player sees the names of their friends highlighted in the tab list. */
    val FRIEND_HIGHLIGHT_STYLE =
        SettingKey.ofEnum(key("friend", "highlight-style"), defaultValue = FriendHighlightStyle.BOLD)

    // Nametag

    val SHOW_NAMETAGS = SettingKey.ofBoolean(key("nametag", "show-nametags"), defaultValue = true)

    // Queue
    val AUTO_QUEUE_AFTER_RECONNECT = SettingKey.ofBoolean(key("queue", "auto-queue-after-reconnect"), defaultValue = true)

    // Language
    /** The language of surf-core's texts; [LanguageOverride.AUTO] follows the client language. */
    val LANGUAGE_OVERRIDE = SettingKey.ofEnum(key("language", "override"), defaultValue = LanguageOverride.AUTO)
}