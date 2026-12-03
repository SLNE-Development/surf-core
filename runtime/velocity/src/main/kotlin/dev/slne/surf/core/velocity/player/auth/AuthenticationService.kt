package dev.slne.surf.core.velocity.player.auth

import dev.slne.surf.api.core.messages.adventure.key
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.redis.codec.UUIDCodec
import dev.slne.surf.redis.libs.redisson.client.codec.ByteArrayCodec
import dev.slne.surf.redis.libs.redisson.client.codec.StringCodec
import dev.slne.surf.redis.libs.redisson.codec.CompositeCodec
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.future.await

/**
 * The token of a transfer between two proxies: the old proxy stores a random token in the client's
 * cookie and its hash in Redis ([preTransfer]); the new proxy checks the cookie against the hash
 * when the client logs in with the transfer intent ([authenticate]). Each token is valid once and
 * for [TOKEN_TTL].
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
        val storedHash = tokenHashes.removeAsync(uuid).await()
        val outcome = TransferTokens.verify(token, storedHash)
        if (outcome != Outcome.VERIFIED) {
            log.atInfo().log("Failed to authenticate the transfer of %s: %s", uuid, outcome)
        }
        return outcome
    }

    suspend fun preTransfer(uuid: UUID, token: ByteArray) {
        tokenHashes.fastPutAsync(uuid, TransferTokens.hash(token), TOKEN_TTL.inWholeSeconds, TimeUnit.SECONDS).await()
    }

    /** Remembers the backend [serverName] of [uuid] for their login on the next proxy. */
    suspend fun rememberLastServer(uuid: UUID, serverName: String) {
        lastServers.fastPutAsync(uuid, serverName, TOKEN_TTL.inWholeSeconds, TimeUnit.SECONDS).await()
    }

    /** The backend [uuid] was on before the transfer, once. */
    suspend fun consumeLastServer(uuid: UUID): String? = lastServers.removeAsync(uuid).await()

    fun init() = Unit
}
