package dev.slne.surf.core.api.nametag

import dev.slne.surf.core.api.nametag.nametag.NametagVisibility
import java.util.*

/** The nametag of a single player. See [SurfNametagApi]. */
public interface NametagCapability {
    public val uuid: UUID

    /** Stops updating this player's nametag until [allowNametagUpdates] is called. */
    public fun preventNametagUpdates(): Unit = SurfNametagApi.preventNametagUpdates(uuid)

    /** Updates this player's nametag again after [preventNametagUpdates]. */
    public fun allowNametagUpdates(): Unit = SurfNametagApi.allowNametagUpdates(uuid)

    /** Shows this player's nametag with [visibility] to every viewer. See [SurfNametagApi.setNametagVisibility]. */
    public fun setNametagVisibility(visibility: NametagVisibility): Unit =
        SurfNametagApi.setNametagVisibility(uuid, visibility)

    /** Returns this player's nametag to the configured visibility. */
    public fun resetNametagVisibility(): Unit = SurfNametagApi.resetNametagVisibility(uuid)
}
