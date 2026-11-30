package dev.slne.surf.core.api.minimap

import dev.slne.surf.core.api.feature.requiredFeatureService
import java.util.*
import net.kyori.adventure.key.Key

private val instance = requiredFeatureService<SurfMinimapApi>("minimap")

interface SurfMinimapApi {

    /**
     * Returns the level ID of the world with [worldKey], or `null` if this server has no such world.
     */
    fun levelId(worldKey: Key): Int?

    /**
     * Returns the level ID last sent to the player with [playerUuid], or `null` if they are offline.
     */
    fun minimapLevelId(playerUuid: UUID): Int?

    companion object : SurfMinimapApi by instance {
        val INSTANCE: SurfMinimapApi get() = instance
    }
}
