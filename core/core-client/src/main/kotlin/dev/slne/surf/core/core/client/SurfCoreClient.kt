package dev.slne.surf.core.core.client

import dev.slne.surf.core.core.client.join.BackendJoinChecks
import dev.slne.surf.core.core.client.player.KnownPlayerNames
import dev.slne.surf.core.core.client.settings.redis.SettingsRedisListener
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.common.CORE_CONNECTION_NAME
import dev.slne.surf.core.core.common.CoreSerializerModule
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.event.LocalSurfEventBusListener
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.remote.ExecuteCommandRedisListener
import dev.slne.surf.core.core.common.server.remote.ShutdownServerRedisListener
import dev.slne.surf.core.core.common.transfer.SendPlayerToProxyListener
import dev.slne.surf.core.core.common.transfer.SendPlayerToServerListener
import dev.slne.surf.rabbitmq.api.ClientRabbitMQApi
import dev.slne.surf.redis.RedisApi
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Owns the single RabbitMQ and Redis connection, both named [CORE_CONNECTION_NAME], that every
 * surf-core feature on a client platform (Paper, Minestom, Velocity) shares.
 *
 * Lifecycle, driven by the platform plugin:
 * 1. [load] once, before any feature is loaded: creates both APIs and registers the Redis state
 *    every platform shares (network event bus, transfers, remote commands, the player session and
 *    server maps, the settings cache sync and [VanishedPlayers]).
 * 2. [connectRabbit] once, right after [load]. Clients register nothing on RabbitMQ before
 *    freezing, so features may send requests from their own load phase onwards.
 * 3. Features load and register everything Redis needs before freezing (event listeners,
 *    request handlers, sync structures, event types).
 * 4. [connectRedis] once, after every feature has loaded and before any feature is enabled.
 * 5. [disable] once, after every feature has been disabled.
 *
 * [connectRabbit], [connectRedis] and [disable] are idempotent.
 */
object SurfCoreClient {
    @Volatile
    private var rabbit: ClientRabbitMQApi? = null

    @Volatile
    private var redis: RedisApi? = null

    // Set from the platform's start and shutdown threads; each step runs at most once.
    private val rabbitConnected = AtomicBoolean()
    private val redisConnected = AtomicBoolean()
    private val disabled = AtomicBoolean()

    val rabbitApi: ClientRabbitMQApi
        get() = rabbit ?: error("SurfCoreClient.load(dataPath) has not been called yet")

    val redisApi: RedisApi
        get() = redis ?: error("SurfCoreClient.load(dataPath) has not been called yet")

    /** Whether [load] ran, i.e. the connections exist (they may not be connected yet). */
    val isLoaded: Boolean get() = rabbit != null

    @Synchronized
    fun load(dataPath: Path) {
        if (rabbit != null) return

        rabbit = ClientRabbitMQApi.create(
            CORE_CONNECTION_NAME,
            dataPath,
            CoreSerializerModule.module
        )
        val redisApi = RedisApi.create(CORE_CONNECTION_NAME)
        redis = redisApi

        // Network events, transfers and remote commands of the core.
        redisApi.subscribeToEvents(LocalSurfEventBusListener)
        redisApi.subscribeToEvents(SendPlayerToServerListener)
        redisApi.subscribeToEvents(SendPlayerToProxyListener)
        redisApi.registerRequestHandler(ShutdownServerRedisListener)
        redisApi.registerRequestHandler(ExecuteCommandRedisListener)
        // Every backend answers the proxy's join checks, also where `join` is off (NET-20).
        BackendJoinChecks.register(redisApi)

        // Shared maps: online players and servers (created by touching the services).
        PlayerSessionService.INSTANCE
        SurfServerService.INSTANCE

        // State every platform reads, independent of which features it hosts: the proxy caches
        // settings too, and Minestom and Velocity have no vanish feature of their own.
        redisApi.subscribeToEvents(SettingsRedisListener)
        VanishedPlayers.register(redisApi)
    }

    suspend fun connectRabbit() {
        if (!rabbitConnected.compareAndSet(false, true)) return
        rabbitApi.freezeAndConnect()
    }

    suspend fun connectRedis() {
        if (!redisConnected.compareAndSet(false, true)) return
        withContext(Dispatchers.IO) {
            redisApi.freezeAndConnect()
        }
        // The change bus is a raw pub/sub channel, independent of the frozen surf-redis registry.
        Changes.connect(redisApi)
    }

    /** Convenience for [connectRabbit] followed by [connectRedis]. */
    suspend fun enable() {
        connectRabbit()
        connectRedis()
    }

    /** Starts the background work every platform needs once connected (name suggestions cache). */
    fun start(scope: CoroutineScope) {
        KnownPlayerNames.startPulling(scope)
    }

    suspend fun disable() {
        if (!disabled.compareAndSet(false, true)) return

        if (redisConnected.get()) {
            Changes.disconnect()
            withContext(Dispatchers.IO) {
                redisApi.disconnect()
            }
        }

        if (rabbitConnected.get()) {
            rabbitApi.disconnect()
        }
    }
}
