package dev.slne.surf.core.core.common

/**
 * The key of a Redis structure owned by surf-core: `surf-core:<feature>:<name>`.
 *
 * Every raw Redisson key, cache and sync structure of every feature is named with this function,
 * so all surf-core data on Redis lives below one prefix. See `docs/protocol.md`.
 */
fun coreRedisKey(feature: String, name: String): String = "$CORE_CONNECTION_NAME:$feature:$name"

/** Former name of [coreRedisKey], kept so branches written against it still compile. */
@Deprecated("Renamed", ReplaceWith("coreRedisKey(feature, name)"))
fun playerRedisKey(feature: String, name: String): String = coreRedisKey(feature, name)
