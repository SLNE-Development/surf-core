package dev.slne.surf.core.api.chat.message

import dev.slne.surf.api.core.messages.adventure.buildText
import java.util.UUID
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/** Renders a chat message for one viewer (their UUID and audience). */
public typealias MessageContextRenderer = (viewerUUID: UUID, viewAudience: Audience) -> Component

/**
 * One chat message on its way through the chat pipeline of this server, see
 * [dev.slne.surf.core.api.chat.processor.PreChatProcessor]. It is a working object, deliberately
 * mutable: processors replace [messageData], [cancel] the message, change who sees it ([viewers])
 * and how ([render]). It has no value semantics (no `copy`, identity `equals`); create a new one
 * instead of copying.
 *
 * @param messageData the message as it stands now
 * @param isCancelled whether a processor (or another plugin) stopped the message
 * @param viewers who will see the message; processors may add or remove audiences
 * @param render how the message is shown to each viewer
 */
public class MessageContext(
    public var messageData: MessageData,
    public var isCancelled: Boolean,
    public val viewers: MutableSet<Audience>,
    public var render: MessageContextRenderer = defaultRenderer(),
) {
    /** Stops the message: it is not shown, later pre processors do not run. */
    public fun cancel() {
        isCancelled = true
    }

    /** Runs [editBlock] on this context and returns it. */
    public fun edit(editBlock: MessageContext.() -> Unit): MessageContext {
        editBlock()
        return this
    }

    override fun toString(): String =
        "MessageContext(messageData=$messageData, isCancelled=$isCancelled, viewers=${viewers.size})"

    public companion object {
        /** The renderer of a context nobody formatted: an error text. */
        public fun defaultRenderer(): MessageContextRenderer = { _, _ ->
            buildText {
                appendErrorPrefix()
                error("Internal chat formatting error: no renderer set for message context")
            }
        }
    }
}
