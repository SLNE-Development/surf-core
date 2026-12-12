package dev.slne.surf.core.core.client.settings.menu

import dev.slne.surf.core.api.settings.setting.AdvancementMessageVisibility
import dev.slne.surf.core.api.settings.setting.DirectMessageSenders
import dev.slne.surf.core.api.settings.setting.FriendHighlightStyle
import dev.slne.surf.core.api.settings.setting.LanguageOverride
import dev.slne.surf.core.api.settings.setting.SettingKeys
import net.kyori.adventure.key.Key

/**
 * The settings shown in the settings menu by setting name, in display order. Their names and
 * descriptions are in `i18n/settings` (`settings.setting.<id>.*`).
 */
val settingKeyMappings = mapOf(
    SettingKeys.CONNECTION_MESSAGES to SettingKeyDisplay("connection-messages", Key.key("ender_pearl"), SettingCategory.CHAT),
    SettingKeys.CHAT_DEATH_MESSAGES to SettingKeyDisplay("death-messages", Key.key("red_bed"), SettingCategory.CHAT),
    SettingKeys.CHAT_ADVANCEMENT_MESSAGES to SettingKeyDisplay(
        "advancement-messages",
        Key.key("experience_bottle"),
        SettingCategory.CHAT,
        options = listOf(
            SettingOption(AdvancementMessageVisibility.ALL.name, "settings.option.advancements-all"),
            SettingOption(AdvancementMessageVisibility.OWN.name, "settings.option.advancements-own"),
            SettingOption(AdvancementMessageVisibility.NONE.name, "settings.option.advancements-none"),
        ),
    ),
    // One entry for both settings: on for everyone, on for friends only, or off.
    SettingKeys.DIRECT_MESSAGES to SettingKeyDisplay(
        "direct-messages",
        Key.key("paper"),
        SettingCategory.CHAT,
        options = listOf(
            SettingOption(
                "true",
                "settings.option.direct-messages-everyone",
                mapOf(SettingKeys.DIRECT_MESSAGE_SENDERS.name to DirectMessageSenders.EVERYONE.name),
            ),
            SettingOption(
                "true",
                "settings.option.direct-messages-friends",
                mapOf(SettingKeys.DIRECT_MESSAGE_SENDERS.name to DirectMessageSenders.FRIENDS.name),
            ),
            SettingOption("false", "settings.option.disabled"),
        ),
    ),
    SettingKeys.CHAT_PINGS to SettingKeyDisplay("chat-pings", Key.key("bell"), SettingCategory.CHAT),
    SettingKeys.CLAN_CHAT_MESSAGES to SettingKeyDisplay("clan-chat", Key.key("writable_book"), SettingCategory.CLAN),
    SettingKeys.CLAN_INVITES to SettingKeyDisplay("clan-invites", Key.key("shield"), SettingCategory.CLAN),
    SettingKeys.FRIEND_NOTIFICATIONS to SettingKeyDisplay("friend-notifications", Key.key("heart_of_the_sea"), SettingCategory.FRIENDS),
    SettingKeys.FRIEND_REQUESTS to SettingKeyDisplay("friend-requests", Key.key("emerald"), SettingCategory.FRIENDS),
    SettingKeys.FRIEND_REQUEST_NOTIFICATIONS to SettingKeyDisplay(
        "friend-request-notifications",
        Key.key("player_head"),
        SettingCategory.FRIENDS,
    ),
    SettingKeys.FRIEND_SOUNDS to SettingKeyDisplay("friend-sounds", Key.key("amethyst_shard"), SettingCategory.FRIENDS),
    SettingKeys.FRIEND_HIGHLIGHT_STYLE to SettingKeyDisplay(
        "friend-highlight-style",
        Key.key("book"),
        SettingCategory.FRIENDS,
        options = listOf(
            SettingOption(FriendHighlightStyle.NONE.name, "settings.option.friend-highlight-none"),
            SettingOption(FriendHighlightStyle.BOLD.name, "settings.option.friend-highlight-bold"),
            SettingOption(FriendHighlightStyle.UNDERLINE.name, "settings.option.friend-highlight-underline"),
        ),
    ),
    SettingKeys.LOBBY_SCROLL_SOUND to SettingKeyDisplay("lobby-scroll-sound", Key.key("note_block"), SettingCategory.LOBBY),
    SettingKeys.SHOW_NAMETAGS to SettingKeyDisplay("show-nametags", Key.key("name_tag"), SettingCategory.GENERAL),
    SettingKeys.LANGUAGE_OVERRIDE to SettingKeyDisplay(
        "language",
        Key.key("book"),
        SettingCategory.GENERAL,
        options = listOf(
            SettingOption(LanguageOverride.AUTO.name, "settings.option.language-auto"),
            SettingOption(LanguageOverride.DE.name, "settings.option.language-de"),
            SettingOption(LanguageOverride.EN.name, "settings.option.language-en"),
        ),
    ),
    SettingKeys.AUTO_QUEUE_AFTER_RECONNECT to SettingKeyDisplay("auto-queue", Key.key("recovery_compass"), SettingCategory.GENERAL),
).mapKeys { it.key.name }
