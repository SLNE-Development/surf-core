package dev.slne.surf.core.core.client.chat.ai

import com.github.benmanes.caffeine.cache.Caffeine
import com.openai.client.OpenAIClientAsync
import com.openai.client.okhttp.OpenAIOkHttpClientAsync
import com.openai.models.moderations.Moderation
import com.openai.models.moderations.ModerationCreateParams
import com.sksamuel.aedile.core.asLoadingCache
import dev.slne.surf.core.core.client.chat.config.AiModerationThresholds
import dev.slne.surf.core.core.client.chat.config.aiModerationConfig
import dev.slne.surf.core.core.client.chat.config.openAiApiKey
import com.openai.core.LogLevel
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationCategory
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationAction
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationResult
import it.unimi.dsi.fastutil.objects.Object2DoubleMap
import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration
import kotlinx.coroutines.future.await

object OpenAiService {
    private val REQUEST_TIMEOUT: java.time.Duration = java.time.Duration.ofSeconds(5)
    private const val MAX_RETRIES = 1

    /** Stops asking OpenAI for a minute after five failed classifications in a row. */
    private val breaker = CircuitBreaker(failureThreshold = 5, openFor = 1.minutes)

    /** What a client was built with; it is rebuilt when the key or the log level changes. */
    private data class ClientSettings(val apiKey: String, val logLevel: LogLevel)

    @Volatile
    private var current: Pair<ClientSettings, OpenAIClientAsync>? = null

    private fun client(): OpenAIClientAsync {
        val settings = ClientSettings(openAiApiKey, aiModerationConfig.logLevel)
        current?.let { (builtWith, client) -> if (builtWith == settings) return client }

        // Without these the client waits up to 10 minutes per request and retries twice.
        val client = OpenAIOkHttpClientAsync.builder()
            .apiKey(settings.apiKey)
            .logLevel(settings.logLevel)
            .timeout(REQUEST_TIMEOUT)
            .maxRetries(MAX_RETRIES)
            .build()
        current = settings to client
        return client
    }

    private val scoreCache = Caffeine
        .newBuilder()
        .maximumSize(10_000)
        .expireAfterWrite(3.hours.toJavaDuration())
        .asLoadingCache<ModerationInput, Object2DoubleMap<ModerationCategory>> {
            fetchCategoryScores(it)
        }

    /**
     * Classifies [message] of [messageType]; `null` while OpenAI is considered unavailable after
     * repeated failures (see [CircuitBreaker]), so an outage neither piles up requests nor logs a
     * stack trace per message.
     *
     * @throws Exception if the request to OpenAI fails
     */
    suspend fun classifyChatMessage(
        message: String,
        messageType: String
    ): ModerationClassificationResult? {
        val config = aiModerationConfig
        val input = ModerationInput(model = config.model, message = message, messageType = messageType)

        val cached = scoreCache.getIfPresent(input)
        val categoryScores = if (cached != null) {
            cached
        } else {
            if (!breaker.allowsRequest()) return null

            try {
                scoreCache.get(input).also { breaker.recordSuccess() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                breaker.recordFailure()
                throw e
            }
        }

        val flaggedScores = Object2DoubleOpenHashMap<ModerationCategory>()
        for (category in ModerationCategory.entries) {
            val threshold = category.threshold(config.thresholds) ?: continue
            val score = categoryScores.getDouble(category)

            if (score >= threshold.coerceIn(0.0, 1.0)) {
                flaggedScores.put(category, score)
            }
        }

        return ModerationClassificationResult(decideAction(flaggedScores.keys), flaggedScores)
    }

    private suspend fun fetchCategoryScores(
        input: ModerationInput
    ): Object2DoubleMap<ModerationCategory> {
        val params = ModerationCreateParams.builder()
            .model(input.model)
            .input(
                buildString {
                    appendLine("[GAME_CHAT: MINECRAFT]")
                    appendLine("[MESSAGE_TYPE: ${input.messageType}]")
                    append(input.message)
                }
            )
            .build()

        val result = client().moderations()
            .create(params)
            .await()
            .results()
            .single()

        return categoryScoresByAi(result.categoryScores())
    }

    private fun decideAction(categories: Set<ModerationCategory>): ModerationClassificationAction {
        for (action in ModerationClassificationAction.reversedEntries) {
            if (action.categories.any { categories.contains(it) }) return action
        }

        return ModerationClassificationAction.NONE
    }

    private fun categoryScoresByAi(scores: Moderation.CategoryScores): Object2DoubleMap<ModerationCategory> {
        val map = Object2DoubleOpenHashMap<ModerationCategory>()

        map.put(ModerationCategory.HARASSMENT, scores.harassment())
        map.put(ModerationCategory.HARASSMENT_THREATENING, scores.harassmentThreatening())
        map.put(ModerationCategory.HATE, scores.hate())
        map.put(ModerationCategory.HATE_THREATENING, scores.hateThreatening())
        map.put(ModerationCategory.ILLICIT, scores.illicit())
        map.put(ModerationCategory.ILLICIT_VIOLENT, scores.illicitViolent())
        map.put(ModerationCategory.SELF_HARM, scores.selfHarm())
        map.put(ModerationCategory.SELF_HARM_INSTRUCTIONS, scores.selfHarmInstructions())
        map.put(ModerationCategory.SELF_HARM_INTENT, scores.selfHarmIntent())
        map.put(ModerationCategory.SEXUAL, scores.sexual())
        map.put(ModerationCategory.SEXUAL_MINORS, scores.sexualMinors())
        map.put(ModerationCategory.VIOLENCE, scores.violence())
        map.put(ModerationCategory.VIOLENCE_GRAPHIC, scores.violenceGraphic())

        return map
    }

    private fun ModerationCategory.threshold(thresholds: AiModerationThresholds): Double? = when (this) {
        ModerationCategory.HARASSMENT -> thresholds.harassment
        ModerationCategory.HARASSMENT_THREATENING -> thresholds.harassmentThreatening
        ModerationCategory.HATE -> thresholds.hate
        ModerationCategory.HATE_THREATENING -> thresholds.hateThreatening
        ModerationCategory.ILLICIT -> thresholds.illicit
        ModerationCategory.ILLICIT_VIOLENT -> thresholds.illicitViolent
        ModerationCategory.SELF_HARM -> thresholds.selfHarm
        ModerationCategory.SELF_HARM_INSTRUCTIONS -> thresholds.selfHarmInstructions
        ModerationCategory.SELF_HARM_INTENT -> thresholds.selfHarmIntent
        ModerationCategory.SEXUAL -> thresholds.sexual
        ModerationCategory.SEXUAL_MINORS -> thresholds.sexualMinors
        ModerationCategory.VIOLENCE -> null
        ModerationCategory.VIOLENCE_GRAPHIC -> thresholds.violenceGraphic
    }
}
