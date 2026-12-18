package dev.slne.surf.core.api.settings.setting

/**
 * From whom a player accepts private messages while [SettingKeys.DIRECT_MESSAGES] is on
 * (setting `chat:direct-message-senders`). With [SettingKeys.DIRECT_MESSAGES] off nobody reaches
 * them, whatever this says.
 */
public enum class DirectMessageSenders {
    /** Every player. */
    EVERYONE,

    /** Only the player's friends. */
    FRIENDS;

    /** Whether a message from a sender is accepted; [isFriend] tells whether the sender is a friend. */
    public fun accepts(isFriend: Boolean): Boolean = when (this) {
        EVERYONE -> true
        FRIENDS -> isFriend
    }
}
