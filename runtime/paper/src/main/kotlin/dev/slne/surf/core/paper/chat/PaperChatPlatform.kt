package dev.slne.surf.core.paper.chat

import dev.slne.surf.core.paper.coroutine.launchIo
import com.google.auto.service.AutoService
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.platform.receivesSignedMessage
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.paper.chat.service.SignedMessageSender
import dev.slne.surf.core.paper.chat.util.schedulePingSound
import dev.slne.surf.core.paper.plugin
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit

@AutoService(ChatPlatform::class)
class PaperChatPlatform : ChatPlatform {
    override fun hasPermission(uuid: UUID, permission: String) =
        Bukkit.getPlayer(uuid)?.hasPermission(permission) ?: false

    override fun sendMessage(uuid: UUID, message: Component) {
        Bukkit.getPlayer(uuid)?.sendMessage(message)
    }

    override fun broadcast(permission: String?, render: (language: String) -> Component) {
        val rendered = HashMap<String, Component>()
        fun inLanguage(language: String) = rendered.getOrPut(language) { render(language) }

        for (player in Bukkit.getOnlinePlayers()) {
            if (permission != null && !player.hasPermission(permission)) continue
            player.sendMessage(inLanguage(SurfTranslations.language(player.uniqueId)))
        }

        Bukkit.getConsoleSender().sendMessage(inLanguage(Languages.FALLBACK))
    }

    override fun deleteMessage(signature: SignedMessage.Signature) {
        server.deleteMessage(signature)
    }

    override fun onlinePlayerCount() = Bukkit.getOnlinePlayers().size

    override fun isOnline(uuid: UUID) = Bukkit.getPlayer(uuid) != null

    override fun playPingSound(uuid: UUID) {
        Bukkit.getPlayer(uuid)?.schedulePingSound()
    }

    override fun teleportToPlayer(who: UUID, target: UUID) {
        val whoPlayer = Bukkit.getPlayer(who) ?: return
        val targetPlayer = Bukkit.getPlayer(target) ?: return

        whoPlayer.teleportAsync(targetPlayer.location)
    }

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) {
        plugin.launchIo { block() }
    }

    override suspend fun sendSignedMessage(
        senderUuid: UUID,
        targetUuid: UUID,
        signedMessage: SignedMessage,
        contentComponent: Component,
        requiredSetting: String?
    ) {
        val sender = Bukkit.getPlayer(senderUuid)

        if (sender == null) {
            plugin.logger.warning("Tried to send signed message from offline player $senderUuid to $targetUuid!")
            return
        }

        val target = Bukkit.getPlayer(targetUuid)
        if (target != null) {
            if (!receivesSignedMessage(targetUuid, requiredSetting)) return
            SignedMessageSender.sendLocalSignedMessage(sender, target, contentComponent, signedMessage)
        } else {
            SignedMessageSender.sendRemoteSignedMessage(
                sender,
                targetUuid,
                contentComponent,
                signedMessage,
                requiredSetting
            )
        }
    }
}
