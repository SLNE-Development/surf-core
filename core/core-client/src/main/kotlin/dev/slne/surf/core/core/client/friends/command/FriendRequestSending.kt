package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.friendRequestsDisabledMessage
import dev.slne.surf.core.core.client.friends.util.commandArgument
import dev.slne.surf.core.core.client.friends.util.displayName
import dev.slne.surf.core.core.client.friends.util.roundUpToMinutes
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDuration
import dev.slne.surf.core.core.client.util.hasJoinedNetwork
import java.util.*
import kotlin.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * Sends a friend request from [sender] to [target].
 *
 * Returns the message to show [sender] when no request was sent, and `null` once one was. A [target]
 * who never joined the network ([hasJoined]) is reported like an unknown name.
 */
suspend fun sendFriendRequest(
    sender: UUID,
    target: SurfPlayer?,
    language: String = SurfTranslations.language(sender),
    hasJoined: suspend (UUID) -> Boolean = ::hasJoinedNetwork,
): Component? {
    if (target == null) return SurfTranslations.translate(language, "friends.request.player-not-found")
    if (sender == target.uuid) return SurfTranslations.translate(language, "friends.request.self")
    if (!hasJoined(target.uuid)) return SurfTranslations.translate(language, "friends.request.player-not-found")

    val result = SurfFriendsApi.sendFriendRequest(sender, target.uuid)

    if (result is FriendRequestCreateResult.Success) return null

    return failureMessage(result, target.lastKnownName(), language)
}

/**
 * The message in [language] explaining why [result] sent no request to the player called
 * [targetName], or `null` on success.
 *
 * A request blocked by an ignore gets the same message as one the target does not accept at all,
 * so the sender cannot tell that one of both ignores the other.
 */
internal fun failureMessage(result: FriendRequestCreateResult, targetName: String?, language: String): Component? =
    when (result) {
        is FriendRequestCreateResult.Success -> null
        is FriendRequestCreateResult.AlreadyFriends -> playerMessage("friends.request.already-friends", targetName, language)
        is FriendRequestCreateResult.AlreadySentFriendRequest -> playerMessage("friends.request.already-sent", targetName, language)
        is FriendRequestCreateResult.AlreadyReceivedFriendRequest ->
            alreadyReceivedMessage(targetName, result.targetUuid, language)
        is FriendRequestCreateResult.OnCooldown -> onCooldownMessage(targetName, result.remaining, language)
        is FriendRequestCreateResult.Blocked,
        is FriendRequestCreateResult.RequestsDisabled -> friendRequestsDisabledMessage(targetName, language)
    }

private fun playerMessage(key: String, targetName: String?, language: String) =
    SurfTranslations.translate(language, key, "player" to displayName(targetName))

private fun alreadyReceivedMessage(targetName: String?, targetUuid: UUID, language: String) = SurfTranslations.translate(
    language, "friends.request.already-received",
    "player" to displayName(targetName),
    "accept" to SurfTranslations.translate(language, "friends.request.accept-button")
        .clickEvent(ClickEvent.runCommand("/friend accept ${commandArgument(targetName, targetUuid)}")),
)

private fun onCooldownMessage(targetName: String?, remaining: Duration, language: String) = SurfTranslations.translate(
    language, "friends.request.cooldown",
    "player" to displayName(targetName),
    "remaining" to remaining.roundUpToMinutes().formatDuration(language),
)
