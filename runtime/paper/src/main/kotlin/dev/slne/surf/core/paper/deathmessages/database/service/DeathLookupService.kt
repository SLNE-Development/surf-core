package dev.slne.surf.core.paper.deathmessages.database.service

import dev.slne.surf.core.core.common.deathmessages.rpc.DeathQuery
import dev.slne.surf.core.paper.deathmessages.command.subcommand.DeathLookupFilter
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.repository.DeathRepository
import java.util.*

/** `/death lookup`: every filter runs in the database (no inventories are transferred). */
object DeathLookupService {
    /**
     * The deaths of [filter] searched on [ownServer], whose worlds are [localWorlds] (deaths
     * without a server in those count as its own).
     */
    suspend fun lookup(filter: DeathLookupFilter, ownServer: String, localWorlds: List<UUID>): List<Death> =
        DeathRepository.findDeaths(query(filter, ownServer, localWorlds))

    /** The database search of [filter], see [lookup]. */
    fun query(filter: DeathLookupFilter, ownServer: String, localWorlds: List<UUID>): DeathQuery = DeathQuery(
        playerUuid = filter.playerUuid,
        server = filter.server,
        // only this server's worlds are known here; old deaths of another server cannot be told apart
        legacyWorlds = if (filter.server == ownServer) localWorlds else emptyList(),
        worldUuid = filter.worldUuid,
        after = filter.after,
        radius = filter.radius,
        centerX = filter.centerX,
        centerY = filter.centerY,
        centerZ = filter.centerZ,
        limit = filter.limit.coerceIn(1, DeathQuery.MAX_LIMIT),
        withItems = false,
    )
}
