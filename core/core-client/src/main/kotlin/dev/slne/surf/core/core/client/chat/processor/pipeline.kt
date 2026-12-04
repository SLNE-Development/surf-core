package dev.slne.surf.core.core.client.chat.processor

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import kotlin.coroutines.cancellation.CancellationException

private val log = logger()

/**
 * A pre processor that remembers something about the messages it lets pass (the last message of
 * the spam protection, the slow chat cooldown). It only remembers a message in [commit], which
 * runs once every pre processor let the message pass: a message a later processor blocks was
 * never sent and must not count.
 *
 * A processor may reserve something for a message it lets pass in [process], e.g. so concurrent
 * messages of one sender do not all pass before the first is remembered. Every message that is
 * not committed (blocked by any processor, or a processor failed) is [release]d instead, by every
 * committing processor, also the ones that never saw it.
 */
interface CommittingPreChatProcessor : PreChatProcessor {
    /** Remembers the message of [context], which every pre processor let pass. */
    fun commit(context: MessageContext)

    /**
     * Drops what [process] reserved for the message of [context], which was not sent. Called for
     * messages this processor did not process or reserve anything for too.
     */
    fun release(context: MessageContext) {}
}

/**
 * Runs the pre processors of this server on [context]. A context that is already cancelled (e.g.
 * by another plugin) is returned as is: none of the processors runs, nothing is counted.
 */
suspend fun runPreProcessors(context: MessageContext): MessageContext {
    if (context.isCancelled) {
        return context
    }

    FeatureMetrics.chatMessage()

    return runPreProcessors(context, ChatProcessorRegistry.preChatProcessors) { processor ->
        FeatureMetrics.chatBlocked(processor.javaClass.simpleName.removeSuffix("PreChatProcessor").lowercase())
    }
}

/**
 * Runs [processors] on [context] until one cancels it ([onBlocked] is told which). If none does,
 * every [CommittingPreChatProcessor] among them remembers the message; otherwise, and if a
 * processor fails, every one of them releases it.
 */
internal suspend fun runPreProcessors(
    context: MessageContext,
    processors: Iterable<PreChatProcessor>,
    onBlocked: (PreChatProcessor) -> Unit = {},
): MessageContext {
    if (context.isCancelled) {
        return context
    }

    var current = context
    var committed = false

    try {
        for (processor in processors) {
            current = processor.processAsync(current)

            if (current.isCancelled) {
                onBlocked(processor)
                return current
            }
        }

        for (processor in processors) {
            if (processor is CommittingPreChatProcessor) {
                processor.commit(current)
            }
        }

        committed = true
        return current
    } finally {
        if (!committed) {
            for (processor in processors) {
                if (processor is CommittingPreChatProcessor) {
                    processor.release(current)
                }
            }
        }
    }
}

/**
 * Runs the post processors on [context] in the background: they talk to the microservice, Redis
 * and OpenAI, and the command or chat event that delivered the message must not wait for them.
 */
fun launchPostProcessors(context: MessageContext) {
    ChatPlatform.launchAsync { runPostProcessors(context) }
}

suspend fun runPostProcessors(context: MessageContext) {
    runPostProcessors(context, ChatProcessorRegistry.postChatProcessors)
}

/**
 * Runs [processors] on [context] one after another, in isolation: the message was already
 * delivered when post processors run, so a processor that fails (e.g. the AI moderation without a
 * reachable API) is logged and neither keeps the remaining processors from running nor fails the
 * command or chat event that sent the message.
 *
 * They run in order because the AI moderation marks the history entry the log processor writes
 * as deleted; see [ChatProcessorRegistry.registerDefaults] for the order.
 */
suspend fun runPostProcessors(context: MessageContext, processors: Iterable<PostChatProcessor>) {
    for (processor in processors) {
        try {
            processor.process(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.atWarning()
                .withCause(e)
                .log("Post chat processor %s failed for message %s", processor.javaClass.name, context.messageData.messageUuid)
        }
    }
}
