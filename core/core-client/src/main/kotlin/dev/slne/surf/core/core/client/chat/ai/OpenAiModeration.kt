package dev.slne.surf.core.core.client.chat.ai

import dev.slne.surf.core.core.common.chat.aimoderation.ModerationCategory
import it.unimi.dsi.fastutil.objects.Object2DoubleMap
import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The wire format of OpenAI's moderation endpoint (`POST /v1/moderations`), the only OpenAI call
 * surf-core makes. Written out here instead of embedding the openai-java SDK, which brought about
 * 26,000 classes into every plugin jar for this one request.
 */
internal object OpenAiModeration {
    const val ENDPOINT = "https://api.openai.com/v1/moderations"

    private val json = Json { ignoreUnknownKeys = true }

    /** The key of each category in `results[].category_scores`. */
    val categoryKeys: Map<ModerationCategory, String> = mapOf(
        ModerationCategory.HARASSMENT to "harassment",
        ModerationCategory.HARASSMENT_THREATENING to "harassment/threatening",
        ModerationCategory.HATE to "hate",
        ModerationCategory.HATE_THREATENING to "hate/threatening",
        ModerationCategory.ILLICIT to "illicit",
        ModerationCategory.ILLICIT_VIOLENT to "illicit/violent",
        ModerationCategory.SELF_HARM to "self-harm",
        ModerationCategory.SELF_HARM_INSTRUCTIONS to "self-harm/instructions",
        ModerationCategory.SELF_HARM_INTENT to "self-harm/intent",
        ModerationCategory.SEXUAL to "sexual",
        ModerationCategory.SEXUAL_MINORS to "sexual/minors",
        ModerationCategory.VIOLENCE to "violence",
        ModerationCategory.VIOLENCE_GRAPHIC to "violence/graphic",
    )

    /** The request body classifying [input] with [model]. */
    fun requestBody(model: String, input: String): String = buildJsonObject {
        put("model", JsonPrimitive(model))
        put("input", JsonPrimitive(input))
    }.toString()

    /**
     * The category scores of the single result in [responseBody]. A category the response does
     * not contain scores 0.0.
     *
     * @throws IllegalArgumentException when the body is no moderation response with exactly one result
     */
    fun categoryScores(responseBody: String): Object2DoubleMap<ModerationCategory> {
        val results = runCatching { json.parseToJsonElement(responseBody).jsonObject["results"]?.jsonArray }
            .getOrNull()
        requireNotNull(results) { "not a moderation response: ${responseBody.take(200)}" }
        require(results.size == 1) { "expected one moderation result, got ${results.size}" }

        val scores = results.single().jsonObject["category_scores"] as? JsonObject
            ?: throw IllegalArgumentException("moderation result without category_scores")

        val map = Object2DoubleOpenHashMap<ModerationCategory>()
        for ((category, key) in categoryKeys) {
            map.put(category, (scores[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0)
        }
        return map
    }

    /** OpenAI's error message in an error response (`{"error":{"message":…}}`), if there is one. */
    fun errorMessage(responseBody: String): String? = runCatching {
        json.parseToJsonElement(responseBody).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
    }.getOrNull()
}

/** What the OpenAI moderation client logs (config `ai-moderation.log-level`). */
enum class OpenAiLogLevel {
    /** Nothing; a failed request still reaches the caller, which logs it. */
    OFF,

    /** Failed requests with OpenAI's error message. */
    ERROR,

    /** Also every request's status and duration. */
    INFO,

    /** Also the request and response bodies (contain chat messages). */
    DEBUG,
}
