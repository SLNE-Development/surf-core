package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.api.SurfCommunityPlayer
import dev.slne.surf.core.api.friends.result.FriendshipRemoveResult
import dev.slne.surf.core.core.client.friends.util.resolveUsername
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translatedConfirmation
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * Asks [player] to confirm ending the friendship with [friend]; [click] ends it.
 */
suspend fun friendRemoveConfirmation(player: UUID, friend: UUID, click: ClickEvent<*>): Component {
    val friendName = resolveUsername(friend) ?: friend.toString()
    val language = SurfTranslations.language(player)

    return translatedConfirmation(
        language,
        SurfTranslations.translate(language, "friends.remove.question", "friend" to friendName),
        SurfTranslations.translator.raw("friends.remove.warning", language),
        click
    )
}

/**
 * Ends the friendship of [clicker] with [friend] once [clicker] confirmed it.
 */
suspend fun handleFriendRemoveClick(clicked: Audience, clicker: UUID, friend: UUID) {
    val result = SurfCommunityPlayer(clicker).removeFriendship(friend)

    if (result is FriendshipRemoveResult.NotFriends) {
        clicked.sendTranslated("friends.remove.not-friends")
    }
}
