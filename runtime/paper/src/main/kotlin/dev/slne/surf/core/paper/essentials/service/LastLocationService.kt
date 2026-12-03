package dev.slne.surf.core.paper.essentials.service

import java.util.*
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Location

/**
 * Where each online player was before their last command or plugin teleport, for `/back`. Written
 * from the teleport events, which fire on the region thread of each player (Folia), so the map is
 * concurrent; an entry is dropped when the player leaves.
 */
class LastLocationService {
    private val latestLocations = ConcurrentHashMap<UUID, Location>()

    /** The last location of [uuid], `null` when there is none or its world is no longer loaded. */
    fun getLatestLocation(uuid: UUID): Location? = latestLocations[uuid]?.takeIf { it.isWorldLoaded }

    fun setLatestLocation(uuid: UUID, location: Location) {
        latestLocations[uuid] = location.clone()
    }

    fun forget(uuid: UUID) {
        latestLocations.remove(uuid)
    }

    companion object {
        val INSTANCE = LastLocationService()
    }
}

val lastLocationService get() = LastLocationService.INSTANCE
