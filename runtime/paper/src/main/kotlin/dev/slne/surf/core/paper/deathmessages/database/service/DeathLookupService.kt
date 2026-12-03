package dev.slne.surf.core.paper.deathmessages.database.service

import dev.slne.surf.core.core.common.deathmessages.rpc.DeathQuery
import dev.slne.surf.core.paper.deathmessages.command.subcommand.DeathLookupFilter
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.repository.DeathRepository
import java.util.*

/** `/death lookup`: every filter runs in the database (no inventories are transferred). */
object DeathLookupService {
    /** The deaths of [filter]; [localWorlds] are the worlds of this server (for deaths without server). */
    suspend fun lookup(filter: DeathLookupFilter, localWorlds: List<UUID>): List<Death> =
        DeathRepository.findDeaths(query(filter, localWorlds))

    /** The database search of [filter]. */
    fun query(filter: DeathLookupFilter, localWorlds: List<UUID>): DeathQuery = DeathQuery(
        playerUuid = filter.playerUuid,
        server = filter.server,
        legacyWorlds = if (filter.server == null) emptyList() else localWorlds,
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
