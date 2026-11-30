package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.core.client.friends.util.displayName
import dev.slne.surf.core.core.client.friends.util.resolveUsername
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.i18n.unknownPageMessage
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import java.util.*
import net.kyori.adventure.text.Component

/** The friend list in [language]. */
private fun friendPagination(language: String): Pagination<LocalFriendEntry> = translatedPagination(language) {
    title { append(SurfTranslations.translate(language, "friends.list.title")) }

    rowRenderer { row, _ ->
        listOf(
            buildText {
                append(CommonComponents.EM_DASH)
                appendSpace()
                if (row.onlineServer != null) {
                    append(
                        SurfTranslations.translate(
                            language, "friends.list.entry-online",
                            "player" to row.friendDisplayName, "server" to row.onlineServer
                        )
                    )
                } else {
                    append(SurfTranslations.translate(language, "friends.list.entry-offline", "player" to row.friendDisplayName))
                }
            }
        )
    }
}

/**
 * One friend in the list; [onlineServer] is the display name of their server, `null` while they
 * are offline.
 */
private data class LocalFriendEntry(
    val friendName: String,
    val friendDisplayName: Component,
    val onlineServer: String?,
)

/**
 * The friend list of [player] as it is shown to [viewer] (the player themself). Vanished friends
 * the viewer may not see (see [PlayerVisibility.canSee]) are listed as offline.
 */
suspend fun friendListComponent(player: UUID, page: Int = 1, viewer: PlayerViewer): Component {
    val language = SurfTranslations.language(player)
    val friendList = SurfFriendsApi.friendships(player)

    if (friendList.isEmpty()) {
        return SurfTranslations.translate(language, "friends.list.empty")
    }

    unknownPageMessage(language, page, friendList.size)?.let { return it }

    val unknownServer = SurfTranslations.translator.raw("common.server.unknown", language)
    val online = ObjectArrayList<LocalFriendEntry>()
    val offline = ObjectArrayList<LocalFriendEntry>()

    for ((_, friendUuid) in friendList) {
        val onlinePlayer = PlayerVisibility.network.findOnlinePlayer(viewer, friendUuid)
        val knownName = resolveUsername(friendUuid)
        // Never leave a friend out because their name is unknown to the lookup service.
        val friendName = knownName ?: friendUuid.toString()

        if (onlinePlayer != null) {
            online.add(
                LocalFriendEntry(
                    friendName = friendName,
                    friendDisplayName = displayName(knownName),
                    onlineServer = onlinePlayer.currentServer?.displayName ?: unknownServer
                )
            )
        } else {
            offline.add(
                LocalFriendEntry(
                    friendName = friendName,
                    friendDisplayName = displayName(knownName),
                    onlineServer = null
                )
            )
        }
    }

    online.addAll(offline)

    return buildText {
        append(friendPagination(language).renderComponent(online, page))
    }
}
