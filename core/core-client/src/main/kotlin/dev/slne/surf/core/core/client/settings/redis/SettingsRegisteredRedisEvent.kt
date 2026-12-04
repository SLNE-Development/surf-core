package dev.slne.surf.core.core.client.settings.redis

import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

/**
 * A server registered the settings [settingNames] that were new or got a new default value. Every
 * server (Paper, Minestom, Velocity) reloads its registry, so it accepts values of settings that
 * plugins created on other servers after it started.
 */
@Serializable
data class SettingsRegisteredRedisEvent(
    val settingNames: Set<String>
) : RedisEvent()
