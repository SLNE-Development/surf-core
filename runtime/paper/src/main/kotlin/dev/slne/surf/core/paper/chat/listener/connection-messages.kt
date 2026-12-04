package dev.slne.surf.core.paper.chat.listener

import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageHandling
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageMode
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageRecipients
import dev.slne.surf.core.core.client.chat.message.format.buildConnectionMessage
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player

fun createJoinMessage(player: Player) =
    buildConnectionMessage(player.name, luckPermsPrefix(player.uniqueId), joined = true)

fun createQuitMessage(player: Player) =
    buildConnectionMessage(player.name, luckPermsPrefix(player.uniqueId), joined = false)

/**
 * How the join/quit listener treats [player]'s vanilla message [vanillaMessage], see
 * [ConnectionMessageHandling.mode].
 */
fun connectionMessageMode(player: Player, vanillaMessage: Component?): ConnectionMessageMode =
    ConnectionMessageHandling.mode(
        vanillaMessagePresent = vanillaMessage != null,
        configEnabled = chatConfig.connectionMessageConfig.enabled,
        playerVanished = VanishedPlayers.isVanished(player.uniqueId),
    )

/**
 * Sends the announced join/quit [message] of [player] to the console and to every player on this
 * server who sees it, see [receivesConnectionMessage].
 */
fun broadcastConnectionMessage(player: Player, message: Component) {
    val alwaysShow = alwaysShowsConnectionMessages(player)

    forEachPlayer { viewer ->
        if (receivesConnectionMessage(alwaysShow, viewer)) {
            viewer.sendMessage(message)
        }
    }

    Bukkit.getConsoleSender().sendMessage(message)
}

/** Whether the join/quit messages of [player] reach every viewer, whatever their setting. */
fun alwaysShowsConnectionMessages(player: Player): Boolean =
    player.hasPermission(CorePermissions.Chat.CONNECTION_MESSAGE_ALWAYS_SHOW)

/**
 * Whether [viewer] gets a join/quit message of a player ([playerAlwaysShow]: see
 * [alwaysShowsConnectionMessages]), see [ConnectionMessageRecipients.receives].
 */
fun receivesConnectionMessage(playerAlwaysShow: Boolean, viewer: Player): Boolean =
    ConnectionMessageRecipients.receives(playerAlwaysShow) {
        SurfSettingsApi.getSettingValue(viewer.uniqueId, SettingKeys.CONNECTION_MESSAGES)
    }
