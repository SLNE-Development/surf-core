package dev.slne.surf.core.core.common.change

import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.libs.redisson.api.RTopic
import dev.slne.surf.redis.libs.redisson.client.codec.StringCodec
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * The change bus of surf-core: one plain Redis pub/sub channel, [CHANNEL], carrying small JSON
 * objects such as `{"type":"config","feature":"tab","scope":"server:lobby01"}`.
 *
 * Every message has a string field `type`; the other fields depend on the type and are documented
 * in `docs/change-events.md`. The channel is deliberately not a surf-redis event (those are bound
 * to Kotlin class names), so anything that can talk to Redis, a web interface for example, can
 * publish a change and every server reloads the affected part.
 *
 * Usage, on the microservice and on every client:
 * ```
 * Changes.subscribe("config") { change -> reload(change.string("feature")) }
 * Changes.publish("config") { put("feature", "tab"); put("scope", "global") }
 * ```
 * Handlers can be registered at any time, also before [connect]. Messages published before
 * [connect] are dropped with a warning (there is nobody to tell yet).
 */
object Changes {
    /** The Redis pub/sub channel every change is published on. */
    const val CHANNEL = "surf-core:changes"

    /** The field every message carries. */
    const val TYPE_FIELD = "type"

    private val log = logger()

    private val handlers = ConcurrentHashMap<String, CopyOnWriteArrayList<ChangeHandler>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("surf-core-changes") + SurfErrorReporter.coroutineHandler("changes"))

    @Volatile
    private var topic: RTopic? = null
    private var listenerId: Int? = null

    /**
     * Starts listening on [CHANNEL] through the (connected) [redis] connection. Called once by the
     * platform plugin or the microservice after its Redis connection is up; later calls are ignored.
     */
    @Synchronized
    fun connect(redis: RedisApi) {
        if (topic != null) return
        val topic = redis.redisson.getTopic(CHANNEL, StringCodec.INSTANCE)
        listenerId = topic.addListener(String::class.java) { _, message -> dispatch(message) }
        this.topic = topic
    }

    /** Stops listening; handlers stay registered. */
    @Synchronized
    fun disconnect() {
        val topic = topic ?: return
        listenerId?.let { runCatching { topic.removeListener(it) } }
        listenerId = null
        this.topic = null
    }

    /**
     * Stops listening, cancels the handlers still running and removes every handler. Called once
     * on shutdown (by `SurfCoreClient.disable` and the microservice), before Redis is closed, so
     * no handler runs against a closed connection afterwards.
     */
    @Synchronized
    fun close() {
        disconnect()
        scope.coroutineContext.cancelChildren()
        handlers.clear()
    }

    /**
     * Calls [handler] for every message of [type] (also the ones this process published itself).
     * Handlers run on a background dispatcher; an exception is logged and does not affect others.
     */
    fun subscribe(type: String, handler: ChangeHandler): ChangeSubscription {
        val list = handlers.computeIfAbsent(type) { CopyOnWriteArrayList() }
        list += handler
        return ChangeSubscription { list -= handler }
    }

    /** Publishes [change], which must carry a string [TYPE_FIELD]. Returns the number of receivers. */
    suspend fun publish(change: JsonObject): Long {
        requireNotNull((change[TYPE_FIELD] as? JsonPrimitive)?.takeIf { it.isString }) {
            "A change needs a string field '$TYPE_FIELD': $change"
        }
        val topic = topic
        if (topic == null) {
            log.atWarning().log("Change %s not published: the change bus is not connected yet", change)
            return 0
        }
        return topic.publishAsync(change.toString()).await()
    }

    /** Publishes a message of [type] with the fields [fields] adds. */
    suspend fun publish(type: String, fields: JsonObjectBuilder.() -> Unit = {}): Long =
        publish(change(type, fields))

    /** Builds a message of [type] with the fields [fields] adds, without publishing it. */
    fun change(type: String, fields: JsonObjectBuilder.() -> Unit = {}): JsonObject = buildJsonObject {
        put(TYPE_FIELD, JsonPrimitive(type))
        fields()
    }

    /** Hands [raw] to the handlers of its type. Visible for tests. */
    internal fun dispatch(raw: String) {
        val change = ChangeMessages.parse(raw) ?: run {
            log.atWarning().log("Ignoring malformed change on %s: %s", CHANNEL, raw)
            return
        }
        FeatureMetrics.changeEvent(change.type)
        val handlers = handlers[change.type].orEmpty()
        for (handler in handlers) {
            scope.launch {
                try {
                    handler.onChange(change)
                } catch (e: CancellationException) {
                    // close() on shutdown, not a failure of the handler.
                    throw e
                } catch (e: Exception) {
                    log.atSevere().withCause(e).log("Change handler for '%s' failed on %s", change.type, raw)
                }
            }
        }
    }
}

/** Reacts to one change message. */
fun interface ChangeHandler {
    suspend fun onChange(change: ChangeMessage)
}

/** Returned by [Changes.subscribe]; [unsubscribe] removes the handler again. */
fun interface ChangeSubscription {
    fun unsubscribe()
}
