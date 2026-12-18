package dev.slne.surf.core.api.chat

import dev.slne.surf.core.api.chat.entry.IgnoreListEntry
import java.util.*
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component

/** What a single player has and can do in the chat feature. See [SurfChatApi]. */
public interface ChatCapability {
    public val uuid: UUID

    /** The ignore list of this player as cached on this server. */
    public val cachedIgnoreList: List<IgnoreListEntry>
        get() = SurfChatApi.cachedIgnoreList(uuid)

    /** Loads the ignore list of this player and caches it on this server. */
    public suspend fun ignoreList(): List<IgnoreListEntry> = SurfChatApi.ignoreList(uuid)

    /**
     * Sends [signedMessage] from this player, who must be on this server, to the player
     * identified by [targetUuid] anywhere in the network.
     */
    public suspend fun sendSignedMessage(
        targetUuid: UUID,
        signedMessage: SignedMessage,
        contentComponent: Component
    ): Unit = SurfChatApi.sendSignedMessage(uuid, targetUuid, signedMessage, contentComponent)
}
