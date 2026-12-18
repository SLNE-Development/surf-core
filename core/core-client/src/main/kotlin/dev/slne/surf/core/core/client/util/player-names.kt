package dev.slne.surf.core.core.client.util

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.asLoadingCache
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.api.core.service.PlayerLookupService
import dev.slne.surf.core.core.client.player.rpc.playerRpcService
import dev.slne.surf.core.core.common.player.PlayerSessionService
import java.util.*
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException

/*
 * The one place that turns uuids into names and back. Used by SurfCoreApi.player(name) and
 * HistoryCapability.lastKnownName(); everything else asks those.
 *
 * Sources, in order:
 * 1. the players online in the network (their session),
 * 2. the network's player records (`surf_players`, the last name a player joined with),
 * 3. Mojang (PlayerLookupService).
 *
 * Mojang only knows premium accounts, so it cannot name players of an offline-mode network (dev and
 * test networks, whose players have offline uuids); the records know every player that ever
 * joined, whatever their uuid. Lookups past the online players are cached for two minutes.
 */

private val usernameSources: List<suspend (UUID) -> String?> = listOf(
    { uuid -> playerRpcService.findByUuid(uuid)?.name },
    { uuid -> PlayerLookupService.getUsername(uuid) },
)

private val uuidSources: List<suspend (String) -> UUID?> = listOf(
    { name -> playerRpcService.findByName(name)?.uuid },
    { name -> PlayerLookupService.getUuid(name) },
)

private val offlineUsernames = Caffeine.newBuilder()
    .maximumSize(10_000)
    .expireAfterWrite(2.minutes)
    .asLoadingCache<UUID, String?> { uuid -> firstResolved(uuid, usernameSources) }

private val offlineUuids = Caffeine.newBuilder()
    .maximumSize(10_000)
    .expireAfterWrite(2.minutes)
    .asLoadingCache<String, UUID?> { name -> firstResolved(name.lowercase(), uuidSources) }

/** The name of the player identified by [uuid], or `null` if no source knows it. */
suspend fun resolvePlayerName(uuid: UUID): String? =
    PlayerSessionService.find(uuid)?.name ?: offlineUsernames.get(uuid)

/** The uuid of the player named [name] (ignoring case), or `null` if no source knows them. */
suspend fun resolvePlayerUuid(name: String): UUID? =
    PlayerSessionService.findByName(name)?.uuid ?: offlineUuids.get(name.lowercase())

/**
 * Whether the player identified by [uuid] ever joined the network. A player found by name need not
 * have: [resolvePlayerUuid] also asks Mojang.
 */
suspend fun hasJoinedNetwork(uuid: UUID): Boolean =
    PlayerSessionService.find(uuid) != null || playerRpcService.findByUuid(uuid) != null

/** The name of the player identified by [uuid], falling back to the uuid itself. */
suspend fun usernameOrUuid(uuid: UUID): String = resolvePlayerName(uuid) ?: uuid.toString()

/**
 * The first non-null answer of [sources] for [key], asked in order. A source that fails is skipped,
 * so an unreachable Mojang API or microservice never hides what another source knows.
 */
internal suspend fun <K : Any, V : Any> firstResolved(key: K, sources: List<suspend (K) -> V?>): V? {
    for (source in sources) {
        val value = try {
            source(key)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (value != null) return value
    }
    return null
}
