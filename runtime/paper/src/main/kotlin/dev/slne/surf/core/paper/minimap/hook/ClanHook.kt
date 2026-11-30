package dev.slne.surf.core.paper.minimap.hook

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.core.client.minimap.tracker.RelationSource
import java.util.*

/**
 * Relates players to the members of their clan.
 */
object ClanHook : RelationSource {
    override suspend fun related(player: UUID): Set<UUID> =
        SurfClanApi.findClanByPlayer(player)?.members?.mapTo(HashSet()) { it.uuid }.orEmpty()
}
