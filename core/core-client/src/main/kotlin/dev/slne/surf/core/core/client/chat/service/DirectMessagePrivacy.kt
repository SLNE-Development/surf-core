package dev.slne.surf.core.core.client.chat.service

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.DirectMessageSenders
import dev.slne.surf.core.api.settings.setting.SettingKey
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.command.INTERACTIVE_RPC_TIMEOUT
import dev.slne.surf.core.core.client.friends.FriendsClient
import dev.slne.surf.core.core.client.settings.service.SettingsService
import java.util.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

private val log = logger()

/** Why a player does not accept a private message; [messageKey] is the text the sender gets. */
enum class DirectMessageRefusal(val messageKey: String) {
    /** They switched private messages off (`chat:direct-messages`). */
    DISABLED("chat.msg.refused-disabled"),

    /** They accept private messages from friends only, and the sender is none. */
    FRIENDS_ONLY("chat.msg.refused-friends-only"),
}

/**
 * Whether a player accepts a private message, by their settings `chat:direct-messages` (on or
 * off) and `chat:direct-message-senders` (everyone or friends only).
 *
 * Friends only is decided by the friends lists of the deciding server. Where there are none (the
 * friends feature is off there) it counts as everyone, so switching friends off does not cut
 * players off from their private messages.
 */
object DirectMessagePrivacy {
    /**
     * Why [receiver] does not accept a private message from [sender], or `null` if they do. Asked
     * by the sender's server before sending, so the sender learns why: from the cache if [receiver]
     * is on this server, otherwise from the microservice. If their settings cannot be loaded this
     * answers `null` and the receiver's server decides alone ([accepts]).
     */
    suspend fun refusal(receiver: UUID, sender: UUID): DirectMessageRefusal? {
        if (SettingsService.isCached(receiver)) return cachedRefusal(receiver, sender)

        val stored = try {
            withTimeoutOrNull(INTERACTIVE_RPC_TIMEOUT) { SettingsService.loadSettingValues(receiver) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.atWarning().log("Could not load the private message settings of %s: %s", receiver, e.toString())
            null
        } ?: return null

        return refusal(
            enabled = stored.valueOf(SettingKeys.DIRECT_MESSAGES),
            senders = stored.valueOf(SettingKeys.DIRECT_MESSAGE_SENDERS),
            isFriend = { isFriend(receiver, sender) },
        )
    }

    /**
     * Whether [receiver] accepts a private message from [sender]. Asked on the receiver's server,
     * where their settings are cached, right before showing the message.
     */
    fun accepts(receiver: UUID, sender: UUID): Boolean = cachedRefusal(receiver, sender) == null

    private fun cachedRefusal(receiver: UUID, sender: UUID): DirectMessageRefusal? = refusal(
        enabled = SurfSettingsApi.getSettingValue(receiver, SettingKeys.DIRECT_MESSAGES),
        senders = SurfSettingsApi.getSettingValue(receiver, SettingKeys.DIRECT_MESSAGE_SENDERS),
        isFriend = { isFriend(receiver, sender) },
    )

    /**
     * Why a receiver who has private messages [enabled] for [senders] refuses a message, or `null`
     * if they accept it. [isFriend] (whether the sender is their friend, `null` if this server
     * cannot tell) is asked only for [DirectMessageSenders.FRIENDS]; `null` counts as a friend.
     */
    inline fun refusal(enabled: Boolean, senders: DirectMessageSenders, isFriend: () -> Boolean?): DirectMessageRefusal? =
        when {
            !enabled -> DirectMessageRefusal.DISABLED
            senders == DirectMessageSenders.EVERYONE -> null
            senders.accepts(isFriend() ?: true) -> null
            else -> DirectMessageRefusal.FRIENDS_ONLY
        }

    /** Whether [sender] is a friend of [receiver], `null` without friends lists on this server. */
    private fun isFriend(receiver: UUID, sender: UUID): Boolean? =
        if (FriendsClient.isLoaded) FriendsClient.friendshipsOf(receiver).any { it.friendUuid == sender } else null

    private fun <T : Any> Map<String, String>.valueOf(key: SettingKey<T>): T =
        get(key.name)?.let(key::deserialize) ?: key.defaultValue
}
