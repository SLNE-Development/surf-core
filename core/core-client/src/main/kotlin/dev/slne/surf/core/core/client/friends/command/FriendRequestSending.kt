package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.friends.utils.displayName
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.friendRequestsDisabledMessage
import dev.slne.surf.core.core.client.friends.util.roundUpToMinutes
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDuration
import java.util.*
import kotlin.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * Sends a friend request from [sender] to [target].
 *
 * Returns the message to show [sender] when no request was sent, and `null` once one was.
 */
suspend fun sendFriendRequest(sender: UUID, target: SurfPlayer?): Component? {
    val language = SurfTranslations.language(sender)

    if (target == null) return SurfTranslations.translate(language, "friends.request.player-not-found")
    if (sender == target.uuid) return SurfTranslations.translate(language, "friends.request.self")

    val result = SurfFriendsApi.sendFriendRequest(sender, target.uuid)

    return failureMessage(result, target, language)
}

/**
 * The message in [language] explaining why [result] sent no request to [target], or `null` on
 * success.
 *
 * A request blocked by an ignore gets the same message as one the target does not accept at all,
 * so the sender cannot tell that one of both ignores the other.
 */
internal fun failureMessage(result: FriendRequestCreateResult, target: SurfPlayer, language: String): Component? =
    when (result) {
        is FriendRequestCreateResult.Success -> null
        is FriendRequestCreateResult.AlreadyFriends -> playerMessage("friends.request.already-friends", target, language)
        is FriendRequestCreateResult.AlreadySentFriendRequest -> playerMessage("friends.request.already-sent", target, language)
        is FriendRequestCreateResult.AlreadyReceivedFriendRequest -> alreadyReceivedMessage(target, language)
        is FriendRequestCreateResult.OnCooldown -> onCooldownMessage(target, result.remaining, language)
        is FriendRequestCreateResult.Blocked,
        is FriendRequestCreateResult.RequestsDisabled -> friendRequestsDisabledMessage(target, language)
    }

private fun playerMessage(key: String, target: SurfPlayer, language: String) =
    SurfTranslations.translate(language, key, "player" to target.displayName())

private fun alreadyReceivedMessage(target: SurfPlayer, language: String) = SurfTranslations.translate(
    language, "friends.request.already-received",
    "player" to target.displayName(),
    "accept" to SurfTranslations.translate(language, "friends.request.accept-button")
        .clickEvent(ClickEvent.runCommand("/friend accept ${target.username}")),
)

private fun onCooldownMessage(target: SurfPlayer, remaining: Duration, language: String) = SurfTranslations.translate(
    language, "friends.request.cooldown",
    "player" to target.displayName(),
    "remaining" to remaining.roundUpToMinutes().formatDuration(language),
)
