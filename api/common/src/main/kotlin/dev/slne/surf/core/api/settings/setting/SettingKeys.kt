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
    /** Whether the player accepts private messages at all; [DIRECT_MESSAGE_SENDERS] narrows down from whom. */
    public val DIRECT_MESSAGES: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("chat", "direct-messages"), defaultValue = true)

    /** From whom the player accepts private messages while [DIRECT_MESSAGES] is on. */
    public val DIRECT_MESSAGE_SENDERS: SettingKey<DirectMessageSenders> =
        SettingKey.ofEnum(key("chat", "direct-message-senders"), defaultValue = DirectMessageSenders.EVERYONE)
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
    public val FRIEND_HIGHLIGHT_BOLD: SettingKey<Boolean> =
        SettingKey.ofBoolean(key("friend", "highlight-bold"), defaultValue = true)

    /** How the player sees the names of their friends highlighted in the tab list. */
    public val FRIEND_HIGHLIGHT_STYLE: SettingKey<FriendHighlightStyle> =
        SettingKey.ofEnum(key("friend", "highlight-style"), defaultValue = FriendHighlightStyle.BOLD)

    // Nametag

    public val SHOW_NAMETAGS: SettingKey<Boolean> = SettingKey.ofBoolean(key("nametag", "show-nametags"), defaultValue = true)

    // Queue
    public val AUTO_QUEUE_AFTER_RECONNECT: SettingKey<Boolean> = SettingKey.ofBoolean(key("queue", "auto-queue-after-reconnect"), defaultValue = true)

    // Language
    /** The language of surf-core's texts; [LanguageOverride.AUTO] follows the client language. */
    public val LANGUAGE_OVERRIDE: SettingKey<LanguageOverride> = SettingKey.ofEnum(key("language", "override"), defaultValue = LanguageOverride.AUTO)
}