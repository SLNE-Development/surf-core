package dev.slne.surf.core.api.vanish.event

import dev.slne.surf.api.core.event.SurfSyncEvent
import java.util.*

/**
 * Fired after the player identified by [playerUuid] has vanished.
 */
public class PlayerVanishEvent(public val playerUuid: UUID) : SurfSyncEvent()
