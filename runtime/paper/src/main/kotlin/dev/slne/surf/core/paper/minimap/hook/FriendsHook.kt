package dev.slne.surf.core.paper.minimap.hook

import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.core.client.minimap.tracker.RelationSource
import java.util.*

/**
 * Relates players to their friends.
 */
object FriendsHook : RelationSource {
    override suspend fun related(player: UUID): Set<UUID> =
        SurfFriendsApi.friendships(player).mapTo(HashSet()) { it.friendUuid }
}
