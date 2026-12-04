package dev.slne.surf.core.core.client.chat.ai

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.asLoadingCache
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.chat.config.AiModerationThresholds
import dev.slne.surf.core.core.client.chat.config.aiModerationConfig
import dev.slne.surf.core.core.client.chat.config.openAiApiKey
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationCategory
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationAction
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationResult
import it.unimi.dsi.fastutil.objects.Object2DoubleMap
import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration
import kotlinx.coroutines.future.await

object OpenAiService {
    private val log = logger()

    /** Bounds one request; a chat message should not wait longer for its classification. */
    private val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(5)

    /** How often a failed request (I/O error, timeout, HTTP 408/409/429/5xx) is sent again. */
    private const val MAX_RETRIES = 1

    /** Stops asking OpenAI for a minute after five failed classifications in a row. */
    private val breaker = CircuitBreaker(failureThreshold = 5, openFor = 1.minutes)

    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(REQUEST_TIMEOUT)
        .build()

    private val endpoint = URI.create(OpenAiModeration.ENDPOINT)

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
        val logLevel = aiModerationConfig.logLevel
        val body = OpenAiModeration.requestBody(
            input.model,
            buildString {
                appendLine("[GAME_CHAT: MINECRAFT]")
                appendLine("[MESSAGE_TYPE: ${input.messageType}]")
                append(input.message)
            }
        )
        if (logLevel >= OpenAiLogLevel.DEBUG) log.atInfo().log("OpenAI moderation request: %s", body)

        val request = HttpRequest.newBuilder(endpoint)
            .timeout(REQUEST_TIMEOUT)
            .header("Authorization", "Bearer $openAiApiKey")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val started = System.nanoTime()
        val response = send(request)
        val millis = (System.nanoTime() - started) / 1_000_000
        val status = response.statusCode()

        if (status !in 200..299) {
            val message = OpenAiModeration.errorMessage(response.body()) ?: response.body().take(200)
            if (logLevel >= OpenAiLogLevel.ERROR) {
                log.atWarning().log("OpenAI moderation failed with HTTP %d after %d ms: %s", status, millis, message)
            }
            throw IOException("OpenAI moderation failed with HTTP $status: $message")
        }
        if (logLevel >= OpenAiLogLevel.INFO) log.atInfo().log("OpenAI moderation answered HTTP %d in %d ms", status, millis)
        if (logLevel >= OpenAiLogLevel.DEBUG) log.atInfo().log("OpenAI moderation response: %s", response.body())

        return OpenAiModeration.categoryScores(response.body())
    }

    /** Sends [request], again up to [MAX_RETRIES] times after an I/O error or a retryable status. */
    private suspend fun send(request: HttpRequest): HttpResponse<String> {
        var attempt = 0
        while (true) {
            val response = try {
                http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (attempt++ < MAX_RETRIES) continue
                throw e
            }
            if (isRetryable(response.statusCode()) && attempt++ < MAX_RETRIES) continue
            return response
        }
    }

    private fun isRetryable(status: Int): Boolean =
        status == 408 || status == 409 || status == 429 || status >= 500

    private fun decideAction(categories: Set<ModerationCategory>): ModerationClassificationAction {
        for (action in ModerationClassificationAction.reversedEntries) {
            if (action.categories.any { categories.contains(it) }) return action
        }

        return ModerationClassificationAction.NONE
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
