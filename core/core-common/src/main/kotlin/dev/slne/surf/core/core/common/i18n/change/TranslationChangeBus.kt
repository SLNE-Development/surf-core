package dev.slne.surf.core.core.common.i18n.change

import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.libs.redisson.api.RTopic
import dev.slne.surf.redis.libs.redisson.client.codec.StringCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The change message of translations on the change bus (`docs/change-events.md`):
 * `{"type":"translation","language":"de","keys":["friends.request.sent"]}`. An empty [keys] list
 * means every key of [language].
 */
@Serializable
data class TranslationChange(
    val language: String,
    val keys: List<String>,
    val type: String = TYPE,
) {
    companion object {
        /** The `type` of translation changes. */
        const val TYPE = "translation"
    }
}

/**
 * Publishes and receives [TranslationChange]s on the Redis pub/sub channel [CHANNEL].
 *
 * **Temporary**: a stand-in for the change bus of session B4 (`Changes.subscribe/publish` on the
 * same channel, same JSON). Only this interface is used by the translations code, so switching to
 * B4's bus means replacing [RedisTranslationChangeBus] and nothing else.
 */
interface TranslationChangeBus {
    /** Announces [change] to every server. */
    fun publish(change: TranslationChange)

    /** Calls [listener] for every translation change published by anyone, including this process. */
    fun subscribe(listener: (TranslationChange) -> Unit)

    companion object {
        /** The plain Redis pub/sub channel every editable-data change is announced on. */
        const val CHANNEL = "surf-core:changes"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /** [change] as the JSON sent on [CHANNEL]. */
        fun encode(change: TranslationChange): String = json.encodeToString(TranslationChange.serializer(), change)

        /**
         * The translation change in [message], or `null` if [message] is no JSON object or another
         * `type` of change (config, features, …), which share the channel.
         */
        fun decode(message: String): TranslationChange? = runCatching {
            val element = json.parseToJsonElement(message) as? JsonObject ?: return null
            if (element["type"]?.jsonPrimitive?.content != TranslationChange.TYPE) return null
            json.decodeFromJsonElement(TranslationChange.serializer(), element)
        }.getOrNull()
    }
}

/**
 * [TranslationChangeBus] on a plain Redisson topic of [redisApi], which must be connected before
 * [publish] or [subscribe] is called.
 */
class RedisTranslationChangeBus(private val redisApi: RedisApi) : TranslationChangeBus {
    private val topic: RTopic by lazy { redisApi.redisson.getTopic(TranslationChangeBus.CHANNEL, StringCodec.INSTANCE) }

    override fun publish(change: TranslationChange) {
        topic.publishAsync(TranslationChangeBus.encode(change))
    }

    override fun subscribe(listener: (TranslationChange) -> Unit) {
        topic.addListener(String::class.java) { _, message ->
            TranslationChangeBus.decode(message)?.let(listener)
        }
    }
}
