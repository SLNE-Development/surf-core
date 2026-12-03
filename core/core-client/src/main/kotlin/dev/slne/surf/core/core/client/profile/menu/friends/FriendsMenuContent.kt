package dev.slne.surf.core.core.client.profile.menu.friends

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.friends.result.FriendRequestRemoveResult
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.command.runServiceAction
import dev.slne.surf.core.core.client.friends.command.NO_SENT_FRIEND_REQUEST_KEY
import dev.slne.surf.core.core.client.friends.command.handleFriendRemoveClick
import dev.slne.surf.core.core.client.friends.friendRequestAnswerFailureMessage
import dev.slne.surf.core.core.client.friends.platform.FriendsPlatform
import dev.slne.surf.core.core.client.friends.util.resolveUsername
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.profile.menu.own.localColored
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.empty
import net.kyori.adventure.text.format.TextDecoration

/**
 * A friend as the friends menu shows them: the details of `/friend info` plus the status.
 * [server] is only set while the friend is [online] (and not hidden from the viewer by vanish).
 *
 * @property language the language of the viewer the menu is shown to
 */
data class FriendMenuEntry(
    val uuid: UUID,
    val name: String,
    val online: Boolean,
    val server: String?,
    val friendsSince: OffsetDateTime,
    val firstSeen: OffsetDateTime?,
    val language: String,
)

/** A pending friend request the viewer received, as the friends menu shows it in [language]. */
data class FriendRequestMenuEntry(
    val senderUuid: UUID,
    val name: String,
    val createdAt: OffsetDateTime,
    val language: String,
)

/** A pending friend request the viewer sent to [targetUuid], as the friends menu shows it in [language]. */
data class SentFriendRequestMenuEntry(
    val targetUuid: UUID,
    val name: String,
    val createdAt: OffsetDateTime,
    val language: String,
)

/**
 * The platform-independent data and texts (`i18n/profile`, `profile.friends.*`) of the friends
 * menus (friend list and received requests), opened from the own-profile menu.
 *
 * Platform modules supply the inventory items and the click handling and take their display
 * names and lore from here, so both platforms render the same menus.
 */
object FriendsMenuContent {

    const val TITLE_KEY = "profile.friends.title"
    const val REQUESTS_TITLE_KEY = "profile.friends.requests-title"
    const val SENT_REQUESTS_TITLE_KEY = "profile.friends.sent-title"

    /** The title of the menu of a single friend. */
    const val FRIEND_TITLE_KEY = "profile.friends.friend-title"

    /** The title of the menu that asks to confirm ending a friendship. */
    const val REMOVE_TITLE_KEY = "profile.friends.remove-title"

    /**
     * The title [key] in [language], set as the container header when the menu opens (the view's
     * constructor string is the German fallback).
     */
    fun title(key: String, language: String): Component = SurfTranslations.translate(language, key)

    private fun text(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        SurfTranslations.translate(language, key, *placeholders)

    /**
     * The friends of [player], online ones first and each group sorted by name. Friends who are
     * vanished and whom [player] may not see (see [PlayerVisibility.canSee]) are listed as offline,
     * exactly like in `/friend list`.
     *
     * The names and first logins of all friends are looked up in parallel, not one friend after the
     * other.
     */
    suspend fun friends(player: UUID): List<FriendMenuEntry> = coroutineScope {
        val viewer = FriendsPlatform.INSTANCE.viewer(player)
        val language = SurfTranslations.language(player)
        val unknownServer = SurfTranslations.translator.raw("profile.friends.unknown", language)

        val entries = SurfFriendsApi.friendships(player).map { friendship ->
            async {
                val friendUuid = friendship.friendUuid
                val visibleFriend = viewer?.let { PlayerVisibility.network.findOnlinePlayer(it, friendUuid) }
                val name = async { resolveUsername(friendUuid) }
                val firstSeen = async { SurfPlayer(friendUuid).firstSeen() }

                FriendMenuEntry(
                    uuid = friendUuid,
                    // Never leave a friend out because their name is unknown to the lookup service.
                    name = name.await() ?: friendUuid.toString(),
                    online = visibleFriend != null,
                    server = visibleFriend?.let { it.currentServer?.displayName ?: unknownServer },
                    friendsSince = friendship.createdAt,
                    firstSeen = firstSeen.await(),
                    language = language,
                )
            }
        }.awaitAll()

        entries.sortedWith(compareByDescending<FriendMenuEntry> { it.online }.thenBy { it.name.lowercase() })
    }

    /** How many pending friend requests [player] received, without looking up their senders. */
    fun receivedRequestCount(player: UUID): Int = SurfFriendsApi.receivedFriendRequests(player).size

    /** How many pending friend requests [player] sent, without looking up their targets. */
    fun sentRequestCount(player: UUID): Int = SurfFriendsApi.sentFriendRequests(player).size

    /** The pending friend requests [player] received, newest first. */
    suspend fun requests(player: UUID): List<FriendRequestMenuEntry> = coroutineScope {
        val language = SurfTranslations.language(player)
        SurfFriendsApi.receivedFriendRequests(player)
            .sortedByDescending { it.createdAt }
            .map {
                async {
                    FriendRequestMenuEntry(
                        senderUuid = it.senderUuid,
                        name = resolveUsername(it.senderUuid) ?: it.senderUuid.toString(),
                        createdAt = it.createdAt,
                        language = language,
                    )
                }
            }
            .awaitAll()
    }

    /** The pending friend requests [player] sent, newest first. */
    suspend fun sentRequests(player: UUID): List<SentFriendRequestMenuEntry> = coroutineScope {
        val language = SurfTranslations.language(player)
        SurfFriendsApi.sentFriendRequests(player)
            .sortedByDescending { it.createdAt }
            .map {
                async {
                    SentFriendRequestMenuEntry(
                        targetUuid = it.targetUuid,
                        name = resolveUsername(it.targetUuid) ?: it.targetUuid.toString(),
                        createdAt = it.createdAt,
                        language = language,
                    )
                }
            }
            .awaitAll()
    }

    /**
     * Revokes the request [player] sent to [target], as `/friend revoke` does. [audience] hears
     * about it if the request does not exist (any more) or the service cannot be reached.
     */
    suspend fun revokeRequest(player: UUID, target: UUID, audience: Audience) {
        runServiceAction(audience) {
            val result = SurfPlayer(player).revokeFriendRequest(target)
            if (result !is FriendRequestRemoveResult.Success) audience.sendTranslated(NO_SENT_FRIEND_REQUEST_KEY)
        }
    }

    /**
     * Accepts ([accept]) or declines the request [player] received from [sender], as the command
     * does. The confirmation of a success is sent by the friends event; [audience] only hears about
     * a failure.
     */
    suspend fun answerRequest(player: UUID, sender: UUID, accept: Boolean, audience: Audience) {
        runServiceAction(audience) {
            val me = SurfPlayer(player)
            val result = if (accept) me.acceptFriendRequest(sender) else me.declineFriendRequest(sender)
            friendRequestAnswerFailureMessage(result, audience.language())?.let(audience::sendMessage)
        }
    }

    /**
     * Ends the friendship of [player] with [friend], as `/friend remove` does after its
     * confirmation. [audience] hears about it if they are no longer friends or the service cannot
     * be reached.
     */
    suspend fun removeFriend(player: UUID, friend: UUID, audience: Audience) {
        runServiceAction(audience) { handleFriendRemoveClick(audience, player, friend) }
    }

    /** The display name of the item of [entry]. */
    fun friendDisplayName(entry: FriendMenuEntry): Component = nameDisplay(entry.name)

    /** The lore of the item of [entry]: status, friendship since and first login (as `/friend info`). */
    fun friendLore(entry: FriendMenuEntry): Array<Component> {
        val language = entry.language
        return arrayOf(
            empty(),
            text(language, "profile.friends.status"),
            if (entry.online) {
                text(language, "profile.friends.online-on", "server" to entry.server)
            } else {
                text(language, "profile.friends.offline")
            },
            empty(),
            text(language, "profile.friends.since"),
            buildText { note(entry.friendsSince.formatDateTime(language)) },
            empty(),
            text(language, "profile.friends.first-login"),
            buildText {
                note(entry.firstSeen?.formatDateTime(language)
                    ?: SurfTranslations.translator.raw("profile.friends.unknown", language))
            },
        )
    }

    fun removeButtonDisplayName(language: String): Component = text(language, "profile.friends.remove-button")

    fun removeButtonLore(language: String): Array<Component> = arrayOf(
        empty(),
        text(language, "profile.friends.remove-button-line-1"),
        text(language, "profile.friends.remove-button-line-2"),
    )

    /** The display name of the item that asks whether to end the friendship with [entry]. */
    fun removeQuestionDisplayName(entry: FriendMenuEntry): Component =
        text(entry.language, "profile.friends.remove-question", "player" to entry.name)

    fun removeQuestionLore(language: String): Array<Component> = arrayOf(
        empty(),
        text(language, "profile.friends.remove-question-line"),
    )

    fun removeConfirmDisplayName(language: String): Component = text(language, "profile.friends.remove-confirm")

    fun removeCancelDisplayName(language: String): Component = text(language, "profile.friends.remove-cancel")

    /** The display name of the item of the request [entry]. */
    fun requestDisplayName(entry: FriendRequestMenuEntry): Component = nameDisplay(entry.name)

    /** The lore of the item of the request [entry]: when it was sent and how to answer it. */
    fun requestLore(entry: FriendRequestMenuEntry): Array<Component> = arrayOf(
        empty(),
        text(entry.language, "profile.friends.sent-at"),
        buildText { note(entry.createdAt.formatDateTime(entry.language)) },
        empty(),
        text(entry.language, "profile.friends.request-accept-line"),
        text(entry.language, "profile.friends.request-deny-line"),
    )

    /** The display name of the button that opens the received requests; [count] are pending. */
    fun requestsButtonDisplayName(language: String, count: Int): Component =
        countButton(SurfTranslations.translator.raw("profile.friends.requests-button", language), count)

    fun requestsButtonLore(language: String): Array<Component> = arrayOf(
        empty(),
        text(language, "profile.friends.requests-button-line"),
    )

    /** The display name of the item of the sent request [entry]. */
    fun sentRequestDisplayName(entry: SentFriendRequestMenuEntry): Component = nameDisplay(entry.name)

    /** The lore of the item of the sent request [entry]: when it was sent and how to revoke it. */
    fun sentRequestLore(entry: SentFriendRequestMenuEntry): Array<Component> = arrayOf(
        empty(),
        text(entry.language, "profile.friends.sent-at"),
        buildText { note(entry.createdAt.formatDateTime(entry.language)) },
        empty(),
        text(entry.language, "profile.friends.revoke-line"),
    )

    /** The display name of the button that opens the sent requests; [count] are pending. */
    fun sentRequestsButtonDisplayName(language: String, count: Int): Component =
        countButton(SurfTranslations.translator.raw("profile.friends.sent-button", language), count)

    fun sentRequestsButtonLore(language: String): Array<Component> = arrayOf(
        empty(),
        text(language, "profile.friends.sent-button-line"),
    )

    fun backDisplayName(language: String): Component = text(language, "profile.friends.back")

    private fun nameDisplay(name: String): Component = buildText {
        localColored(name.toSmallCaps(), TextDecoration.BOLD)
    }

    private fun countButton(label: String, count: Int): Component = buildText {
        localColored(label.toSmallCaps(), TextDecoration.BOLD)
        appendSpace()
        spacer("($count)")
    }
}
