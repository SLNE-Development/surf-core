package dev.slne.surf.core.core.client

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.join.BackendJoinChecks
import dev.slne.surf.core.core.client.player.KnownPlayerNames
import dev.slne.surf.core.core.client.protocol.ProtocolVersionCheck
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
import dev.slne.surf.core.core.common.util.runShutdownSteps
import dev.slne.surf.rabbitmq.api.ClientRabbitMQApi
import dev.slne.surf.redis.RedisApi
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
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
 * [connectRabbit], [connectRedis] and [disable] are idempotent. A connect that failed is not
 * retried: the platform plugin treats it as a failed start and calls [disable].
 */
object SurfCoreClient {
    @Volatile
    private var rabbit: ClientRabbitMQApi? = null

    @Volatile
    private var redis: RedisApi? = null

    /**
     * Where a connection stands. [ATTEMPTED] stays after a failed connect: the connection is
     * neither usable nor retried (surf-rabbitmq and surf-redis cannot connect a frozen API twice),
     * but [disable] still closes whatever the attempt opened.
     */
    private enum class Connection { NEW, ATTEMPTED, CONNECTED }

    // Set from the platform's start and shutdown threads; each step runs at most once.
    private val rabbitConnection = AtomicReference(Connection.NEW)
    private val redisConnection = AtomicReference(Connection.NEW)
    private val disabled = AtomicBoolean()

    /** Whether RabbitMQ is connected (a failed [connectRabbit] leaves this `false`). */
    val isRabbitConnected: Boolean get() = rabbitConnection.get() == Connection.CONNECTED

    /** Whether Redis is connected (a failed [connectRedis] leaves this `false`). */
    val isRedisConnected: Boolean get() = redisConnection.get() == Connection.CONNECTED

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

    /**
     * Connects RabbitMQ. Throws when the broker cannot be reached; a second call after a failure
     * throws again instead of pretending to be connected.
     */
    suspend fun connectRabbit() {
        if (!rabbitConnection.compareAndSet(Connection.NEW, Connection.ATTEMPTED)) {
            if (rabbitConnection.get() == Connection.CONNECTED) return
            error("The RabbitMQ connection of surf-core failed before (or is being made); restart the server")
        }
        rabbitApi.freezeAndConnect()
        rabbitConnection.set(Connection.CONNECTED)
    }

    /**
     * Connects Redis and starts listening on the change bus. Throws when Redis cannot be reached;
     * a second call after a failure throws again.
     */
    suspend fun connectRedis() {
        if (!redisConnection.compareAndSet(Connection.NEW, Connection.ATTEMPTED)) {
            if (redisConnection.get() == Connection.CONNECTED) return
            error("The Redis connection of surf-core failed before (or is being made); restart the server")
        }
        withContext(Dispatchers.IO) {
            redisApi.freezeAndConnect()
        }
        redisConnection.set(Connection.CONNECTED)
        // The change bus is a raw pub/sub channel, independent of the frozen surf-redis registry.
        Changes.connect(redisApi)
        // Changes published between the config store's first load and this point were missed.
        ConfigStore.resyncAfterConnect()
    }

    /** Convenience for [connectRabbit] followed by [connectRedis]. */
    suspend fun enable() {
        connectRabbit()
        connectRedis()
    }

    /**
     * Starts the background work every platform needs once connected: the protocol version check
     * against the microservice and the name suggestions cache.
     */
    fun start(scope: CoroutineScope) {
        ProtocolVersionCheck.start(scope)
        KnownPlayerNames.startPulling(scope)
    }

    /**
     * Closes everything [load] and the connect calls opened, also after a failed start. Every
     * step runs even when an earlier one throws ([runShutdownSteps]). The process is expected to
     * end afterwards: surf-core does not support being enabled again in the same class loader
     * (`/reload`, plugin managers).
     */
    suspend fun disable() {
        if (!disabled.compareAndSet(false, true)) return

        runShutdownSteps {
            step("config store") { ConfigStore.stop() }
            step("translation seeds") { SurfTranslations.stop() }
            step("change bus") { Changes.close() }
            step("redis") {
                if (redisConnection.get() != Connection.NEW) {
                    withContext(Dispatchers.IO) { redis?.disconnect() }
                }
            }
            step("rabbitmq") {
                if (rabbitConnection.get() != Connection.NEW) rabbit?.disconnect()
            }
        }
    }
}
