package dev.slne.surf.core.core.client.chat.processor.pre.validate

import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.processor.CommittingPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.core.client.chat.util.hasPermission
import dev.slne.surf.core.core.client.chat.util.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

fun isRepeatOf(last: String?, current: String) = last != null && last.equals(current, ignoreCase = true)

/**
 * Whether the [messagesSent]-th message within one interval exceeds the limit of [amount]
 * messages per interval; exactly [amount] messages are allowed.
 */
fun exceedsRateLimit(messagesSent: Int, amount: Int) = messagesSent > amount

/** What the spam protection decided for one message. */
enum class SpamVerdict {
    ALLOWED,

    /** The same message as the last one the sender sent; takes precedence over [TOO_FAST]. */
    REPEATED,

    /** More messages within one interval than allowed. */
    TOO_FAST,
}

/**
 * The spam protection's memory of what every sender sent.
 *
 * Only sent messages count: [check] only decides, [record] remembers a message once it was sent,
 * i.e. once no check of the chat pipeline blocked it (see [CommittingPreChatProcessor]). A blocked
 * message neither counts towards the rate limit nor becomes the "last message" a repeat is
 * compared to. A repeat is checked first, so spamming the same message only ever produces the
 * repeat notice, one per attempt.
 *
 * @param intervalMillis the length of one rate limit interval; it starts with the first counted
 * message
 * @param amount how many messages one interval allows
 * @param repeatMemory how long the last message is remembered for the repeat check
 * @param now the clock, in milliseconds
 */
class SpamGuard(
    private val intervalMillis: () -> Long,
    private val amount: () -> Int,
    private val repeatMemory: Duration = 10.minutes,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class State(var windowStart: Long) {
        var count = 0
        var lastMessage: String? = null
        var lastSentAt = 0L
    }

    private val states = Caffeine.newBuilder()
        .expireAfterAccess(repeatMemory.toJavaDuration())
        .build<UUID, State>()

    /** Forgets what is outdated at [time]: the last message after [repeatMemory], the count after an interval. */
    private fun State.expire(time: Long) {
        if (lastMessage != null && time - lastSentAt >= repeatMemory.inWholeMilliseconds) {
            lastMessage = null
        }

        if (time - windowStart >= intervalMillis()) {
            windowStart = time
            count = 0
        }
    }

    /** Decides whether [sender] may send [message]; remembers nothing, see [record]. */
    fun check(sender: UUID, message: String): SpamVerdict {
        var verdict = if (exceedsRateLimit(1, amount())) SpamVerdict.TOO_FAST else SpamVerdict.ALLOWED

        states.asMap().computeIfPresent(sender) { _, state ->
            state.expire(now())

            verdict = when {
                isRepeatOf(state.lastMessage, message) -> SpamVerdict.REPEATED
                exceedsRateLimit(state.count + 1, amount()) -> SpamVerdict.TOO_FAST
                else -> SpamVerdict.ALLOWED
            }

            state
        }

        return verdict
    }

    /** Remembers that [sender] sent [message]: it counts towards the rate limit and is the new last message. */
    fun record(sender: UUID, message: String) {
        states.asMap().compute(sender) { _, existing ->
            val time = now()
            val state = existing ?: State(time)
            state.expire(time)

            if (state.count == 0) state.windowStart = time
            state.count++
            state.lastMessage = message
            state.lastSentAt = time

            state
        }
    }
}

/**
 * Blocks repeated messages and messages beyond the rate limit. A message only counts once the
 * whole pipeline let it pass, see [commit].
 */
object SpamPreChatProcessor : CommittingPreChatProcessor {
    override val order = ProcessorOrder.VALIDATE

    private val guard = SpamGuard(
        intervalMillis = { chatConfig.spamConfig.interval },
        amount = { chatConfig.spamConfig.amount },
    )

    override fun process(context: MessageContext): MessageContext {
        val messageData = context.messageData
        val sender = messageData.sender

        if (sender.hasPermission(CorePermissions.Chat.BYPASS_FILTER)) {
            return context
        }

        val notice = when (guard.check(sender, messageData.plainMessage)) {
            SpamVerdict.ALLOWED -> return context
            SpamVerdict.REPEATED -> ChatRejectionMessages.REPEATED
            SpamVerdict.TOO_FAST -> ChatRejectionMessages.TOO_FAST
        }

        sender.sendTranslated(notice)
        context.cancel()

        return context
    }

    override fun commit(context: MessageContext) {
        val messageData = context.messageData
        val sender = messageData.sender

        if (sender.hasPermission(CorePermissions.Chat.BYPASS_FILTER)) {
            return
        }

        guard.record(sender, messageData.plainMessage)
    }
}
