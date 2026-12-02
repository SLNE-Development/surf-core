package dev.slne.surf.core.core.client.tab.redis

import dev.slne.surf.core.core.client.tab.service.TablistService
import dev.slne.surf.redis.event.OnRedisEvent

object TabRedisEventListener {
    @OnRedisEvent
    fun onUpdate(event: TabEntryUpdateRedisEvent) {
        TablistService.updateEntry(event.toUpdateUuid)
    }
}
