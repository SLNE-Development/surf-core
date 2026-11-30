package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.api.SurfCommunityPlayer
import dev.slne.surf.core.api.friends.utils.displayName
import dev.slne.surf.core.api.friends.utils.toSurfPlayer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import java.util.*
import net.kyori.adventure.text.Component

/**
 * The details of the friendship between [player] and [target] as they are shown to [player].
 */
suspend fun friendInfoComponent(player: UUID, target: UUID): Component {
    val friendShip = SurfCommunityPlayer(player).findFriendship(target)
        ?: error("No friendship found between $player and $target")
    val language = SurfTranslations.language(player)

    return SurfTranslations.translate(
        language, "friends.info.details",
        "friend" to target.toSurfPlayer().displayName(),
        "since" to friendShip.createdAt.formatDateTime(language),
    )
}
