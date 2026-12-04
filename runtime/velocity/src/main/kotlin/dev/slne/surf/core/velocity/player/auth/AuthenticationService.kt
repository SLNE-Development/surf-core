package dev.slne.surf.core.velocity.player.auth

import dev.slne.surf.api.core.messages.adventure.key
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.redis.codec.UUIDCodec
import dev.slne.surf.redis.libs.redisson.client.codec.ByteArrayCodec
import dev.slne.surf.redis.libs.redisson.client.codec.StringCodec
import dev.slne.surf.redis.libs.redisson.codec.CompositeCodec
import dev.slne.surf.redis.sync.map.SyncMap
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.future.await

/**
 * The token of a transfer between two proxies: the old proxy stores a random token in the client's
 * cookie and its hash in Redis ([preTransfer]); the new proxy checks the cookie against the hash
 * when the client logs in with the transfer intent ([authenticate]). Each token is valid once and
 * for [TOKEN_TTL].
 *
 * Mixed versions (only for the 3.0.x release that moved the storage; remove [LegacyTransferMaps]
 * in the release after it): proxies up to v3.0.9 keep the token hash and the last server in the
 * sync maps `player:authentication` and `player:last-server`. This proxy writes both layouts and
 * reads (and clears) both, so transfers between old and new proxies keep working during a rolling
 * update. See docs/deployment-checklist.md.
 */
object AuthenticationService {
    private val log = logger()

    /** How long a token (and the remembered server) stays valid after the old proxy stored it. */
    val TOKEN_TTL = 30.seconds

    private val tokenHashes by lazy {
        SurfCoreClient.redisApi.redisson.getMapCache<UUID, ByteArray>(
            coreRedisKey("player", "transfer-tokens"),
            CompositeCodec(UUIDCodec.INSTANCE, ByteArrayCodec.INSTANCE),
        )
    }

    private val lastServers by lazy {
        SurfCoreClient.redisApi.redisson.getMapCache<UUID, String>(
            coreRedisKey("player", "transfer-last-server"),
            CompositeCodec(UUIDCodec.INSTANCE, StringCodec.INSTANCE),
        )
    }

    private lateinit var legacy: LegacyTransferMaps

    val key = key("surf-core", "transfer-authentification")

    enum class Outcome {
        VERIFIED,

        /** The client sent no cookie. */
        NO_COOKIE,

        /** No token was stored for the player, or it expired or was used already. */
        NO_TOKEN,
        INVALID_TOKEN,

        /** The client did not answer the cookie request in time. */
        TIMEOUT,
    }

    /** Checks [token] (the cookie, `null` if the client sent none) and uses up the stored token. */
    suspend fun authenticate(uuid: UUID, token: ByteArray?): Outcome {
        val storedHash = TransferTokens.takeOnce(
            current = { tokenHashes.removeAsync(uuid).await() },
            legacy = { legacy.takeTokenHash(uuid) },
            onLegacyFailure = ::logLegacyFailure,
        )
        val outcome = TransferTokens.verify(token, storedHash)
        if (outcome != Outcome.VERIFIED) {
            log.atInfo().log("Failed to authenticate the transfer of %s: %s", uuid, outcome)
        }
        return outcome
    }

    suspend fun preTransfer(uuid: UUID, token: ByteArray) {
        val hash = TransferTokens.hash(token)
        tokenHashes.fastPutAsync(uuid, hash, TOKEN_TTL.inWholeSeconds, TimeUnit.SECONDS).await()
        legacy.putTokenHash(uuid, hash)
    }

    /** Remembers the backend [serverName] of [uuid] for their login on the next proxy. */
    suspend fun rememberLastServer(uuid: UUID, serverName: String) {
        lastServers.fastPutAsync(uuid, serverName, TOKEN_TTL.inWholeSeconds, TimeUnit.SECONDS).await()
        legacy.putLastServer(uuid, serverName)
    }

    /** The backend [uuid] was on before the transfer, once. */
    suspend fun consumeLastServer(uuid: UUID): String? = TransferTokens.takeOnce(
        current = { lastServers.removeAsync(uuid).await() },
        legacy = { legacy.takeLastServer(uuid) },
        onLegacyFailure = ::logLegacyFailure,
    )

    private fun logLegacyFailure(e: Exception) {
        log.atWarning().withCause(e).log("Could not use the legacy transfer store of older proxies")
    }

    /**
     * Creates the legacy sync maps; called while the proxy loads, because surf-redis creates sync
     * structures only before it connects.
     */
    fun init() {
        legacy = LegacyTransferMaps(
            tokenHashes = SurfCoreClient.redisApi.createSyncMap(coreRedisKey("player", "authentication"), 5.seconds),
            lastServers = SurfCoreClient.redisApi.createSyncMap(coreRedisKey("player", "last-server"), 5.seconds),
            onWriteFailure = ::logLegacyFailure,
        )
    }
}

/**
 * The transfer storage of proxies up to v3.0.9 (sync maps, see [AuthenticationService]): created
 * with exactly their ids, types and TTL, so both read and write the same Redis layout.
 */
private class LegacyTransferMaps(
    private val tokenHashes: SyncMap<UUID, ByteArray>,
    private val lastServers: SyncMap<UUID, String>,
    private val onWriteFailure: (Exception) -> Unit,
) {
    suspend fun takeTokenHash(uuid: UUID): ByteArray? = take(tokenHashes, uuid)

    suspend fun takeLastServer(uuid: UUID): String? = take(lastServers, uuid)

    suspend fun putTokenHash(uuid: UUID, hash: ByteArray) = put { tokenHashes.putAndAwait(uuid, hash) }

    suspend fun putLastServer(uuid: UUID, serverName: String) = put { lastServers.putAndAwait(uuid, serverName) }

    private suspend fun <V : Any> take(map: SyncMap<UUID, V>, uuid: UUID): V? {
        val value = map.getRemote(uuid) ?: return null
        return value.takeIf { map.removeIfEqualsAndAwait(uuid, it) }
    }

    /** An old proxy not finding the entry only fails its own login; this proxy goes on. */
    private suspend fun put(write: suspend () -> Unit) {
        try {
            write()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onWriteFailure(e)
        }
    }
}
