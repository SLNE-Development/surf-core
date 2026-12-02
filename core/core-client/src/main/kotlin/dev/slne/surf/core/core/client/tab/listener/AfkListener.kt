package dev.slne.surf.core.core.client.tab.listener

import dev.slne.surf.api.core.event.SurfEventHandler
import dev.slne.surf.core.api.playtime.event.AfkStateChangeEvent
import dev.slne.surf.core.core.client.tab.service.TablistService

/**
 * Keeps the afk tag of a player in the tab list in sync with their afk state.
 */
object AfkListener {
    @SurfEventHandler
    fun onAfkStateChange(event: AfkStateChangeEvent) {
        TablistService.updateEntry(event.playerUuid)
    }
}
