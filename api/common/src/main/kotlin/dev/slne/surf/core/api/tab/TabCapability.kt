package dev.slne.surf.core.api.tab

import java.util.*

/** The tab list entry of a single player. See [SurfTabApi]. */
public interface TabCapability {
    public val uuid: UUID

    /** Re-renders this player's tab entry on this server. See [SurfTabApi.updateTabEntry]. */
    public fun updateTabEntry(): Unit = SurfTabApi.updateTabEntry(uuid)

    /** Re-renders this player's tab entry on every server. See [SurfTabApi.broadcastTabEntryUpdate]. */
    public fun broadcastTabEntryUpdate(): Unit = SurfTabApi.broadcastTabEntryUpdate(uuid)
}
