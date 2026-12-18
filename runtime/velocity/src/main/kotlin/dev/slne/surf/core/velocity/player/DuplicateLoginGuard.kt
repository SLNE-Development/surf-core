package dev.slne.surf.core.velocity.player

import dev.slne.surf.api.core.serializer.java.uuid.SerializableStringUUID
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.connection.ConnectionKickMessages
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.redis.libs.redisson.client.codec.StringCodec
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import dev.slne.surf.redis.request.RequestContext
import dev.slne.surf.redis.request.RequestTimeoutException
import java.time.Duration
import java.util.*
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import dev.slne.surf.core.api.SurfCoreApi

/**
 * Keeps one account from being online through two proxies at once.
 *
 * Velocity only knows the players of its own proxy. Before a login opens its session, the proxy
 * looks up the account's session in Redis; if another proxy owns it, that proxy is asked to drop
 * its connection ([EvictRequest], the same as Velocity's `kick-existing-players` within one proxy).
 * A proxy that does not answer is gone, and its session is stale. Logins of the same account are
 * serialized network-wide by a short lock, so two simultaneous logins cannot both pass the check.
 *
 * Verified transfers between proxies are exempt: the old proxy is handing the player over.
 *
 * Works the same on upstream Velocity and on Velocity-CTD: CTD's own cluster check (with Redis
 * enabled) may additionally kick the older connection, which is harmless.
 */
object DuplicateLoginGuard {
    private val log = logger()

    private val LOCK_TTL = 5.seconds
    private val LOCK_WAIT = 1500.milliseconds
    private val EVICT_TIMEOUT = 1500.milliseconds

    @Serializable
    data class EvictRequest(val uuid: SerializableStringUUID, val proxy: String) : RedisRequest()

    @Serializable
    data class EvictResponse(val disconnected: Boolean) : RedisResponse()

    /** Registers the request handler; call from the load phase, before Redis connects. */
    fun register() {
        SurfCoreClient.redisApi.registerRequestHandler(Handler)
    }

    /**
     * Runs [block] (opening the session of [uuid]) holding the network-wide login lock of the
     * account, after the account's connection on another proxy was dropped.
     */
    suspend fun <T> guardLogin(uuid: UUID, transferred: Boolean, block: suspend () -> T): T {
        val lock = SurfCoreClient.redisApi.redisson.getBucket<String>(
            coreRedisKey("player", "login-lock:$uuid"),
            StringCodec.INSTANCE,
        )
        val token = UUID.randomUUID().toString()
        val locked = acquire(lock, token)
        if (!locked) {
            log.atWarning().log("Login lock of %s is still held after %s; continuing without it", uuid, LOCK_WAIT)
        }

        try {
            if (!transferred) {
                evictElsewhere(uuid)
            }
            return block()
        } finally {
            if (locked) {
                withContext(NonCancellable) {
                    runCatching { lock.compareAndSetAsync(token, null).await() }
                }
            }
        }
    }

    private suspend fun acquire(
        lock: dev.slne.surf.redis.libs.redisson.api.RBucket<String>,
        token: String,
    ): Boolean {
        val start = TimeSource.Monotonic.markNow()
        while (true) {
            if (lock.setIfAbsentAsync(token, Duration.ofMillis(LOCK_TTL.inWholeMilliseconds)).await()) {
                return true
            }
            if (start.elapsedNow() >= LOCK_WAIT) {
                return false
            }
            delay(50.milliseconds)
        }
    }

    private suspend fun evictElsewhere(uuid: UUID) {
        val existing = PlayerSessionService.findRemote(uuid) ?: return
        val owner = existing.currentProxyName ?: return
        if (owner == SurfCoreApi.currentProxy().name) {
            // Velocity itself handles a second login on the same proxy.
            return
        }

        val response = try {
            SurfCoreClient.redisApi.sendRequest<EvictResponse>(
                EvictRequest(uuid, owner),
                EVICT_TIMEOUT.inWholeMilliseconds,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: RequestTimeoutException) {
            log.atInfo().log("Proxy %s did not answer for %s; treating its session as stale", owner, uuid)
            return
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("Could not ask proxy %s to drop the connection of %s", owner, uuid)
            return
        }

        if (response.disconnected) {
            log.atInfo().log("Dropped the older connection of %s on proxy %s for a new login", uuid, owner)
        }
    }

    /** Public, because surf-redis finds the handler method by reflection. */
    object Handler {
        @HandleRedisRequest
        fun handle(context: RequestContext<EvictRequest>) {
            val request = context.request
            if (request.proxy != SurfCoreApi.currentProxy().name) {
                return
            }

            val player = plugin.proxy.getPlayer(request.uuid).getOrNull()
            player?.disconnect(ConnectionKickMessages.loggedInElsewhere(SurfTranslations.language(player.uniqueId)))

            @Suppress("DeferredResultUnused")
            context.respond(EvictResponse(player != null))
        }
    }
}
