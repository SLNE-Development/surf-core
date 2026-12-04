package dev.slne.surf.core.minestom.chat

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.messages.adventure.sound
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.minestom.chat.deleteSignedMessage
import dev.slne.surf.api.minestom.chat.sendSignedMessage
import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.platform.receivesSignedMessage
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.minestom.chat.player.boundDisplayName
import dev.slne.surf.core.minestom.chat.service.SignedMessageService
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.minestom.server.adventure.audience.Audiences
import net.minestom.server.sound.SoundEvent
import net.minestom.server.sound.SoundEventKeys

@AutoService(ChatPlatform::class)
class MinestomChatPlatform : ChatPlatform {
    override fun hasPermission(uuid: UUID, permission: String) =
        ConnectionManager.getOnlinePlayerByUuid(uuid)?.hasPermission(permission) ?: false

    override fun sendMessage(uuid: UUID, message: Component) {
        ConnectionManager.getOnlinePlayerByUuid(uuid)?.sendMessage(message)
    }

    override fun broadcast(permission: String?, render: (language: String) -> Component) {
        val rendered = HashMap<String, Component>()
        fun inLanguage(language: String) = rendered.getOrPut(language) { render(language) }

        for (player in ConnectionManager.onlinePlayers) {
            if (permission != null && !player.hasPermission(permission)) continue
            player.sendMessage(inLanguage(SurfTranslations.language(player.uuid)))
        }

        Audiences.console().sendMessage(inLanguage(Languages.FALLBACK))
    }

    override fun deleteMessage(signature: SignedMessage.Signature) {
        ConnectionManager.onlinePlayers.forEach { it.deleteSignedMessage(signature) }
    }

    override fun onlinePlayerCount() = ConnectionManager.onlinePlayerCount

    override fun isOnline(uuid: UUID) = ConnectionManager.getOnlinePlayerByUuid(uuid) != null

    override fun playPingSound(uuid: UUID) {
        val player = ConnectionManager.getOnlinePlayerByUuid(uuid) ?: return

        player.playSound(PING_SOUND, Sound.Emitter.self())
    }

    override fun teleportToPlayer(who: UUID, target: UUID) {
        val whoPlayer = ConnectionManager.getOnlinePlayerByUuid(who) ?: return
        val targetPlayer = ConnectionManager.getOnlinePlayerByUuid(target) ?: return

        val targetInstance = targetPlayer.instance ?: return

        // Into the target's instance, like Paper's teleport into the target's world.
        if (whoPlayer.instance != targetInstance) {
            whoPlayer.setInstance(targetInstance, targetPlayer.position)
        } else {
            whoPlayer.teleport(targetPlayer.position)
        }
    }

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) {
        minestomAsyncScope.launch { block() }
    }

    override suspend fun sendSignedMessage(
        senderUuid: UUID,
        targetUuid: UUID,
        signedMessage: SignedMessage,
        contentComponent: Component,
        requiredSetting: String?
    ) {
        val sender = ConnectionManager.getOnlinePlayerByUuid(senderUuid)

        if (sender == null) {
            log.atWarning()
                .log("Tried to send signed message from offline player $senderUuid to $targetUuid!")
            return
        }

        val target = ConnectionManager.getOnlinePlayerByUuid(targetUuid)

        if (target != null) {
            if (!receivesSignedMessage(targetUuid, requiredSetting)) return
            target.sendSignedMessage(signedMessage, sender.boundDisplayName(), contentComponent)
            return
        }

        // Normal for clan chat, which is sent to every member: nothing to deliver, as on Paper.
        if (!SurfCoreApi.player(targetUuid).isOnline) {
            return
        }

        SignedMessageService.sendRemoteSignedMessage(
            sender,
            targetUuid,
            contentComponent,
            signedMessage,
            requiredSetting
        )
    }

    companion object {
        private val log = logger()

        private val PING_SOUND = sound {
            type(SoundEvent.ENTITY_CHICKEN_EGG)
            source(Sound.Source.PLAYER)
        }
    }
}
