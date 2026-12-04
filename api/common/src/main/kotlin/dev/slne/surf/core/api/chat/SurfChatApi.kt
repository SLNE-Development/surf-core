package dev.slne.surf.core.api.chat

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.chat.entry.HistoryEntry
import dev.slne.surf.core.api.chat.entry.HistoryFilter
import dev.slne.surf.core.api.chat.entry.IgnoreListEntry
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.redirector.MessageRedirector
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import it.unimi.dsi.fastutil.objects.ObjectList
import java.util.*
import kotlinx.coroutines.TimeoutCancellationException
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.SurfRegistration

private val instance = requiredFeatureService<SurfChatApi>("chat")

/**
 * Entry point to chat processing, message history and ignore lists.
 *
 * Everything about a single player is also available through [ChatCapability].
 */
public interface SurfChatApi {
    /**
     * Adds [processor] to the chat pipeline of this server, ordered by [PreChatProcessor.order].
     * Unregister it with the returned handle when the plugin is disabled.
     */
    public fun registerChatProcessor(processor: PreChatProcessor): SurfRegistration

    /**
     * Adds [processor] to the end of the chat pipeline of this server. Unregister it with the
     * returned handle when the plugin is disabled.
     */
    public fun registerChatProcessor(processor: PostChatProcessor): SurfRegistration

    /**
     * Adds [redirector], which receives every chat message sent on this server. Unregister it with
     * the returned handle when the plugin is disabled.
     */
    public fun registerMessageRedirector(redirector: MessageRedirector): SurfRegistration

    /** The ignore list of the player identified by [uuid] as cached on this server. */
    public fun cachedIgnoreList(uuid: UUID): List<IgnoreListEntry>

    /** Loads the ignore list of the player identified by [uuid] and caches it on this server. */
    public suspend fun ignoreList(uuid: UUID): List<IgnoreListEntry>

    /** Deletes the signed message with [signature] for every player on this server. */
    public fun deleteMessage(signature: SignedMessage.Signature)

    /** Deletes [messageData] on every server and marks it deleted by [deleter] in the history. */
    public suspend fun deleteRemoteMessage(deleter: UUID?, messageData: MessageData)

    /**
     * The chat history entries matching [filter], newest first, at most [HistoryFilter.limit].
     *
     * @throws TimeoutCancellationException when the microservice did not answer in time (the only
     *   expected failure; show the player a "try again" text)
     */
    @Throws(TimeoutCancellationException::class)
    public suspend fun lookupHistory(filter: HistoryFilter): ObjectList<HistoryEntry>

    /**
     * Sends [signedMessage] from the player identified by [senderUuid], who must be on this
     * server, to the player identified by [targetUuid] anywhere in the network.
     */
    public suspend fun sendSignedMessage(
        senderUuid: UUID,
        targetUuid: UUID,
        signedMessage: SignedMessage,
        contentComponent: Component
    )

    public companion object : SurfChatApi by instance {
        public val INSTANCE: SurfChatApi get() = instance
    }
}
