package dev.slne.surf.core.api.minimap

import java.util.*

/** The minimap integration state of a single player. See [SurfMinimapApi]. */
public interface MinimapCapability {
    public val uuid: UUID

    /** The level ID last sent to this player's minimap mods, or `null` if they are offline. */
    public fun minimapLevelId(): Int? = SurfMinimapApi.minimapLevelId(uuid)
}
