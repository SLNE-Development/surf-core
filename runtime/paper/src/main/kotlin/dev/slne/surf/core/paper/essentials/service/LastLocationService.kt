package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.api.core.util.mutableObject2ObjectMapOf
import java.util.*
import org.bukkit.Location

class LastLocationService {
    private val _latestLocations = mutableObject2ObjectMapOf<UUID, Location>()

    fun getLatestLocation(uuid: UUID) = _latestLocations[uuid]
    fun setLatestLocation(uuid: UUID, location: Location) {
        _latestLocations[uuid] = location
    }

    companion object {
        val INSTANCE = LastLocationService()
    }
}

val lastLocationService get() = LastLocationService.INSTANCE