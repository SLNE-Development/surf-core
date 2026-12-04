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
 * Only sent messages count. [check] decides and, for a message it allows, reserves its place
 * atomically: until the pipeline either sends the message ([record]) or drops it ([release]), the
 * reservation counts towards the rate limit and is a message a repeat is compared to. So messages
 * of one sender that run through the pipeline at the same time (e.g. direct messages that wait for
 * the ignore check of the microservice) cannot all pass before the first one is counted. A message
 * that was blocked or dropped neither counts towards the rate limit nor becomes the "last message"
 * a repeat is compared to. A repeat is checked first, so spamming the same message only ever
 * produces the repeat notice, one per attempt.
 *
 * Reservations are identified by the message id, so [record] and [release] of a message that
 * holds none (e.g. one of a sender with the bypass permission) change nothing. A reservation that
 * is neither recorded nor released is dropped after [reservationTimeout].
 *
 * @param intervalMillis the length of one rate limit interval; it starts with the first counted
 * message
 * @param amount how many messages one interval allows
 * @param repeatMemory how long the last message is remembered for the repeat check
 * @param reservationTimeout how long a reservation counts at most
 * @param now the clock, in milliseconds
 */
class SpamGuard(
    private val intervalMillis: () -> Long,
    private val amount: () -> Int,
    private val repeatMemory: Duration = 10.minutes,
    private val reservationTimeout: Duration = 1.minutes,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Reservation(val message: String, val reservedAt: Long)

    private class State(var windowStart: Long) {
        var count = 0
        var lastMessage: String? = null
        var lastSentAt = 0L
        val reservations = LinkedHashMap<UUID, Reservation>()
    }

    private val states = Caffeine.newBuilder()
        .expireAfterAccess(repeatMemory.toJavaDuration())
        .build<UUID, State>()

    /**
     * Forgets what is outdated at [time]: the last message after [repeatMemory], the count after
     * an interval, reservations after [reservationTimeout].
     */
    private fun State.expire(time: Long) {
        if (lastMessage != null && time - lastSentAt >= repeatMemory.inWholeMilliseconds) {
            lastMessage = null
        }

        if (time - windowStart >= intervalMillis()) {
            windowStart = time
            count = 0
        }

        reservations.values.removeIf { time - it.reservedAt >= reservationTimeout.inWholeMilliseconds }
    }

    /**
     * Decides whether [sender] may send [message] (with the id [messageId]); if so, reserves its
     * place until [record] or [release].
     */
    fun check(sender: UUID, messageId: UUID, message: String): SpamVerdict {
        lateinit var verdict: SpamVerdict

        states.asMap().compute(sender) { _, existing ->
            val time = now()
            val state = existing ?: State(time)
            state.expire(time)

            verdict = when {
                isRepeatOf(state.lastMessage, message) ||
                        state.reservations.values.any { isRepeatOf(it.message, message) } -> SpamVerdict.REPEATED

                exceedsRateLimit(state.count + state.reservations.size + 1, amount()) -> SpamVerdict.TOO_FAST
                else -> SpamVerdict.ALLOWED
            }

            if (verdict == SpamVerdict.ALLOWED) {
                if (state.count == 0 && state.reservations.isEmpty()) state.windowStart = time
                state.reservations[messageId] = Reservation(message, time)
            }

            state
        }

        return verdict
    }

    /**
     * Remembers that [sender] sent the message [messageId]: it counts towards the rate limit and
     * is the new last message. Does nothing if the message holds no reservation.
     */
    fun record(sender: UUID, messageId: UUID) {
        states.asMap().computeIfPresent(sender) { _, state ->
            val time = now()
            state.expire(time)

            val reservation = state.reservations.remove(messageId) ?: return@computeIfPresent state
            state.count++
            state.lastMessage = reservation.message
            state.lastSentAt = time

            state
        }
    }

    /** Drops the reservation of the message [messageId] of [sender], which was not sent. */
    fun release(sender: UUID, messageId: UUID) {
        states.asMap().computeIfPresent(sender) { _, state ->
            state.reservations.remove(messageId)
            state
        }
    }
}

/**
 * Blocks repeated messages and messages beyond the rate limit. A message only counts once the
 * whole pipeline let it pass, see [commit]; until then it holds a reservation, see [SpamGuard].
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

        val notice = when (guard.check(sender, messageData.messageUuid, messageData.plainMessage)) {
            SpamVerdict.ALLOWED -> return context
            SpamVerdict.REPEATED -> ChatRejectionMessages.REPEATED
            SpamVerdict.TOO_FAST -> ChatRejectionMessages.TOO_FAST
        }

        sender.sendTranslated(notice)
        context.cancel()

        return context
    }

    override fun commit(context: MessageContext) {
        guard.record(context.messageData.sender, context.messageData.messageUuid)
    }

    override fun release(context: MessageContext) {
        guard.release(context.messageData.sender, context.messageData.messageUuid)
    }
}
