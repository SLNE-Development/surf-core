package dev.slne.surf.core.core.client.friends

import dev.slne.surf.core.api.friends.result.FriendRequestStateResult
import dev.slne.surf.core.api.friends.utils.displayName
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.command.NO_RECEIVED_FRIEND_REQUEST_KEY
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component

/**
 * What the player who answered a friend request (by command or by clicking [✔]/[❌]) sees in
 * [language] when it failed; `null` on success, whose confirmation every server sends for the
 * `REQUEST_ACCEPTED`/`REQUEST_DECLINED` event.
 */
fun friendRequestAnswerFailureMessage(result: FriendRequestStateResult, language: String): Component? = when (result) {
    FriendRequestStateResult.Success -> null
    is FriendRequestStateResult.NoFriendRequest -> SurfTranslations.translate(language, NO_RECEIVED_FRIEND_REQUEST_KEY)
}

/**
 * The message the sender sees in [language] for
 * [dev.slne.surf.core.api.friends.result.FriendRequestCreateResult.RequestsDisabled]: [target]
 * turned off the setting `friend:requests`.
 */
fun friendRequestsDisabledMessage(target: SurfPlayer?, language: String): Component =
    SurfTranslations.translate(language, "friends.request.disabled", "player" to target.displayName())
