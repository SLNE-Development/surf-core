package dev.slne.surf.core.core.client.chat.platform

import dev.slne.surf.api.core.util.requiredService
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component

private val platform = requiredService<ChatPlatform>()

/**
 * Bridge to the platform specific server implementation used by the shared chat pipeline.
 */
interface ChatPlatform {
    fun hasPermission(uuid: UUID, permission: String): Boolean
    fun sendMessage(uuid: UUID, message: Component)

    /**
     * Sends a message to every player on this server who has [permission] (every player when
     * `null`) and to the console. [render] builds the message in a language; it is called once
     * per language among the receivers, the console gets German.
     */
    fun broadcast(permission: String?, render: (language: String) -> Component)

    fun deleteMessage(signature: SignedMessage.Signature)
    fun onlinePlayerCount(): Int
    fun isOnline(uuid: UUID): Boolean
    fun playPingSound(uuid: UUID)
    fun teleportToPlayer(who: UUID, target: UUID)
    fun launchAsync(block: suspend CoroutineScope.() -> Unit)

    /**
     * Sends [signedMessage] from the player identified by [senderUuid], who must be on this
     * server, to the player identified by [targetUuid], on this or another server.
     *
     * With [requiredSetting] (the name of a boolean setting), the server hosting the target only
     * shows the message if the target has that setting enabled, see [receivesSignedMessage].
     */
    suspend fun sendSignedMessage(
        senderUuid: UUID,
        targetUuid: UUID,
        signedMessage: SignedMessage,
        contentComponent: Component,
        requiredSetting: String? = null
    )

    companion object : ChatPlatform by platform
}
