package dev.slne.surf.core.core.common.queue.redis

import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.queue.QueueSystem
import dev.slne.surf.redis.RedisApi

/**
 * The Redis connection the queues are stored on: the connection shared by every surf-core
 * feature of the platform.
 */
val redisApi: RedisApi get() = QueueSystem.redisApi

/** The Redis key `surf-core:queue:<key>`. */
fun queueRedisKey(key: String) = coreRedisKey("queue", key)
