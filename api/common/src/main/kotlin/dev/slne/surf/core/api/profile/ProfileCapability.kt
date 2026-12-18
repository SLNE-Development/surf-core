package dev.slne.surf.core.api.profile

import java.util.*

/** The profile of a single player. See [SurfProfileApi]. */
public interface ProfileCapability {
    public val uuid: UUID

    /** Opens this player's own-profile menu, if they are online here. */
    public fun openProfileMenu(): Unit = SurfProfileApi.openOwnProfileMenu(uuid)
}
