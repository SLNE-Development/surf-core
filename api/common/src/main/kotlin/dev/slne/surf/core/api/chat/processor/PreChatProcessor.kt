package dev.slne.surf.core.api.chat.processor

import dev.slne.surf.core.api.chat.message.MessageContext

/**
 * A step of the chat pipeline that runs before a message is shown: it may change, reroute or
 * cancel the message. Register it with `SurfChatApi.registerChatProcessor`.
 *
 * **When it runs.** surf-core calls [processAsync] for every chat message and chat command
 * (`/msg`, …) sent on this server, from a coroutine of the platform's chat handling (on Paper
 * the async chat thread, never the main thread); [processAsync] calls [process] unless overridden.
 * It may suspend, but every message waits for it, so keep it short. Processors run one after
 * another in ascending [order] (processors with the same order in registration order); surf-core's
 * own processors use the orders of their constants. A cancelled context
 * ([MessageContext.isCancelled]) stops the pipeline: later processors do not run.
 *
 * **Failures.** To block a message, cancel the context; do not throw. An exception aborts the
 * pipeline for that message and reaches the platform's chat handling.
 */
public interface PreChatProcessor {
    /** The position in the pipeline; lower runs first. */
    public val order: Int

    /** Processes [context] and returns it (or a changed context), see the class KDoc. */
    public fun process(context: MessageContext): MessageContext

    /** The suspending variant surf-core calls; delegates to [process] by default. */
    public suspend fun processAsync(context: MessageContext): MessageContext = process(context)
}
