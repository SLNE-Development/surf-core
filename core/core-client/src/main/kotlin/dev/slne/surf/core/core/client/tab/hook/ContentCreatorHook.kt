package dev.slne.surf.core.core.client.tab.hook

import dev.slne.surf.core.api.contentcreator.SurfContentCreatorApi
import dev.slne.surf.core.core.client.tab.service.TablistService

object ContentCreatorHook {
    fun registerListener() {
        SurfContentCreatorApi.registerStateChangeListener { playerUuid, _, _ ->
            TablistService.updateEntry(playerUuid)
        }
    }
}
