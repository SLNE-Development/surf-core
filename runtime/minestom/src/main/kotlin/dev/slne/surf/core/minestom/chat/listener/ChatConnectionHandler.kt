package dev.slne.surf.core.minestom.chat.listener

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageHandling
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageMode
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageRecipients
import dev.slne.surf.core.core.client.chat.message.format.buildConnectionMessage
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.chat.message.MinestomMessageFormatter
import net.kyori.adventure.text.Component
import net.minestom.server.adventure.audience.Audiences
import net.minestom.server.entity.Player
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import kotlinx.coroutines.runBlocking

/**
 * Handles the chat side of players joining and leaving the server.
 */
object ChatConnectionHandler {
    /**
     * Loads the ignore list while [player] configures, before they can see any chat message; at
     * most a few seconds, see [IgnoreService.loadOnConnect].
     */
    fun onConfiguration(event: AsyncPlayerConfigurationEvent) {
        if (!event.isFirstConfig) return

        runBlocking { IgnoreService.loadOnConnect(event.player.uuid) }
    }

    /**
     * The join message and, like on Paper, the chat MOTD only follow an announcement (connection
     * messages enabled, player not vanished), see [ConnectionMessageMode]. Unlike Paper there is
     * no vanilla message another plugin could remove, no `PlayerJoinMessageEvent` and no
     * MiniPlaceholders in the MOTD (those are Paper plugins).
     */
    fun onJoin(player: Player) {
        MinestomMessageFormatter.invalidateMentionCache()

        if (mode(player) != ConnectionMessageMode.ANNOUNCE) return

        sendConnectionMessage(player, connectionMessage(player, joined = true))

        if (chatConfig.chatMotdConfig.enabled) {
            player.sendText {
                append(miniMessage.deserialize(chatConfig.chatMotdConfig.message))
            }
        }
    }

    private fun mode(player: Player): ConnectionMessageMode = ConnectionMessageHandling.mode(
        vanillaMessagePresent = true,
        configEnabled = chatConfig.connectionMessageConfig.enabled,
        playerVanished = VanishedPlayers.isVanished(player.uuid),
    )

    fun onQuit(player: Player) {
        MinestomMessageFormatter.invalidateMentionCache()

        val uuid = player.uuid

        if (mode(player) == ConnectionMessageMode.ANNOUNCE) {
            sendConnectionMessage(player, connectionMessage(player, joined = false))
        }

        // The quitting player is still listed as online while the quit is handled.
        IgnoreService.cleanup(uuid, keepIfOnline = false)
    }

    private fun connectionMessage(player: Player, joined: Boolean): Component =
        buildConnectionMessage(player.username, luckPermsPrefix(player.uuid), joined)

    /**
     * Sends the join/quit [message] of [player] to the console and to every player on this server
     * who sees it, see [ConnectionMessageRecipients.receives]. Only called for an announcement.
     */
    private fun sendConnectionMessage(player: Player, message: Component) {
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
