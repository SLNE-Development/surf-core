package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.util.util.coloredPing
import org.bukkit.entity.Player

fun pingCommand() = commandTree("ping") {
    withPermission(CorePermissions.Essentials.PING_COMMAND)
    playerExecutor { player, _ ->
        player.sendTranslated("essentials.ping.self", "ping" to pingComponent(player))
    }

    visibleEntitySelectorArgumentOnePlayer("target") {
        withPermission(CorePermissions.Essentials.PING_COMMAND_OTHER)
        anyExecutor { executor, args ->
            val target: Player by args

            executor.sendTranslated("essentials.ping.other", "player" to target.name, "ping" to pingComponent(target))
        }
    }
}

private fun pingComponent(player: Player) = buildText { coloredPing(player.ping.toLong()) }
