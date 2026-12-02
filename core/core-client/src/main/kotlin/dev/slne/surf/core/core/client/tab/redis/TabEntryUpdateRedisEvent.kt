package dev.slne.surf.core.core.client.tab.redis

import dev.slne.surf.redis.event.RedisEvent
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * Asks every server in the network to re-render the tab entry of [toUpdateUuid].
 */
@Serializable
data class TabEntryUpdateRedisEvent(
    val toUpdateUuid: @Contextual UUID
) : RedisEvent()
