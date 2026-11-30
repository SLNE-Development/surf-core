package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.friends.model.FriendRequest
import dev.slne.surf.core.core.client.friends.util.resolveUsername
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.i18n.unknownPageMessage
import java.time.OffsetDateTime
import java.util.*
import net.kyori.adventure.text.Component

/** The list of open friend requests in [language]. */
private fun requestPagination(language: String): Pagination<LocalFriendRequest> = translatedPagination(language) {
    title { append(SurfTranslations.translate(language, "friends.requests.title")) }

    rowRenderer { row, _ ->
        listOf(
            buildText {
                append(CommonComponents.EM_DASH)
                appendSpace()
                append(
                    SurfTranslations.translate(
                        language, "friends.requests.entry",
                        "player" to row.requesterName,
                        "date" to row.createdAt.formatDateTime(language),
                    )
                )
                hoverEvent(SurfTranslations.translate(language, "friends.requests.entry-hover", "player" to row.requesterName))
                clickRunsCommand("/friend accept ${row.requesterName}")
            }
        )
    }
}

internal data class LocalFriendRequest(
    val requesterName: String,
    val createdAt: OffsetDateTime
)

/**
 * One row per request of [requests], newest first. A sender whose name [nameOf] cannot resolve is
 * listed by their UUID instead of being left out, so a pending request never disappears from the
 * list.
 */
internal suspend fun friendRequestRows(
    requests: Collection<FriendRequest>,
    nameOf: suspend (UUID) -> String?,
): List<LocalFriendRequest> = requests
    .sortedByDescending { it.createdAt }
    .map { LocalFriendRequest(nameOf(it.senderUuid) ?: it.senderUuid.toString(), it.createdAt) }

/**
 * The open friend requests of [player] as they are shown to them.
 */
suspend fun friendRequestListComponent(player: UUID, page: Int = 1): Component {
    val language = SurfTranslations.language(player)
    val friendRequests = SurfFriendsApi.receivedFriendRequests(player)

    if (friendRequests.isEmpty()) {
        return SurfTranslations.translate(language, "friends.requests.empty")
    }

    unknownPageMessage(language, page, friendRequests.size)?.let { return it }

    // Names come from surf-core first: PlayerLookupService alone does not know every account.
    val requesterEntries = friendRequestRows(friendRequests, ::resolveUsername)

    return buildText {
        appendNewline()
        append(requestPagination(language).renderComponent(requesterEntries, page))
    }
}
