package dev.slne.surf.core.minestom.chat.listener

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageRecipients
import dev.slne.surf.core.core.client.chat.message.JoinedPlayers
import dev.slne.surf.core.core.client.chat.message.format.buildConnectionMessage
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.chat.message.MinestomMessageFormatter
import net.kyori.adventure.text.Component
import net.minestom.server.adventure.audience.Audiences
import net.minestom.server.entity.Player

/**
 * Handles the chat side of players joining and leaving the server.
 */
object ChatConnectionHandler {
    /** The players who spawned here, the only ones who get a quit message. */
    private val joinedPlayers = JoinedPlayers()

    fun onJoin(player: Player) {
        MinestomMessageFormatter.invalidateMentionCache()

        val uuid = player.uuid
        joinedPlayers.joined(uuid)
        ChatPlatform.launchAsync { IgnoreService.loadIgnoreList(uuid) }

        sendConnectionMessage(player, connectionMessage(player, joined = true))

        if (chatConfig.chatMotdConfig.enabled) {
            player.sendText {
                append(miniMessage.deserialize(chatConfig.chatMotdConfig.message))
            }
        }
    }

    fun onQuit(player: Player) {
        MinestomMessageFormatter.invalidateMentionCache()

        val uuid = player.uuid

        // Minestom also reports players who disconnect (or are kicked) while being configured,
        // before they ever spawned: they get no quit message, as they got no join message.
        if (joinedPlayers.left(uuid)) {
            sendConnectionMessage(player, connectionMessage(player, joined = false))
        }

        ChatPlatform.launchAsync {
            IgnoreService.cleanup(uuid)
        }
    }

    private fun connectionMessage(player: Player, joined: Boolean): Component =
        buildConnectionMessage(player.username, luckPermsPrefix(player.uuid), joined)

    /**
     * Sends the join/quit [message] of [player] to the console and to every player on this server
     * who sees it, see [ConnectionMessageRecipients.receives]. Nothing is sent with connection
     * messages disabled, and (as on Paper) nothing for a vanished
     * player.
     */
    private fun sendConnectionMessage(player: Player, message: Component) {
        if (!chatConfig.connectionMessageConfig.enabled || VanishedPlayers.isVanished(player.uuid)) {
            return
        }

        val alwaysShow = player.hasPermission(CorePermissions.Chat.CONNECTION_MESSAGE_ALWAYS_SHOW)

        for (viewer in ConnectionManager.onlinePlayers) {
            val receives = ConnectionMessageRecipients.receives(alwaysShow) {
                SurfSettingsApi.getSettingValue(viewer.uuid, SettingKeys.CONNECTION_MESSAGES)
            }

            if (receives) {
                viewer.sendMessage(message)
            }
        }

        Audiences.console().sendMessage(message)
    }
}
