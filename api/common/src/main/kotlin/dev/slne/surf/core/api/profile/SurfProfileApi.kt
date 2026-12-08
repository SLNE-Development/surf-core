package dev.slne.surf.core.api.profile

import dev.slne.surf.core.api.feature.requiredFeatureService
import java.util.*

private val instance = requiredFeatureService<SurfProfileApi>("profile")

/**
 * The profile menu of players (Paper and Minestom).
 */
public interface SurfProfileApi {
    /** Opens the own-profile menu for the player identified by [playerUuid], if they are online here. */
    public fun openOwnProfileMenu(playerUuid: UUID)

    public companion object : SurfProfileApi by instance {
        public val INSTANCE: SurfProfileApi get() = instance
    }
}
