package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.entity.Player

fun teleportToTopCommand() = commandTree("teleporttop") {
    withAliases("tptop")
    withPermission(EssentialsPermissionRegistry.TELEPORT_TOP_COMMAND)
    playerExecutor { player, _ ->
        player.teleportAsync(
            player.world.getHighestBlockAt(player.location).location.clone().add(0.0, 1.25, 0.0)
        )
        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest zum höchsten Block teleportiert.")
        }
    }
    entitySelectorArgumentOnePlayer("player") {
        withPermission(EssentialsPermissionRegistry.TELEPORT_TOP_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player by args
            player.teleportAsync(
                player.world.getHighestBlockAt(player.location).location.clone().add(0.0, 1.25, 0.0)
            )

            executor.sendText {
                appendSuccessPrefix()
                variableValue(player.name)
                success(" wurde zum höchsten Block teleportiert.")
            }

            player.sendText {
                appendSuccessPrefix()
                success("Du wurdest zum höchsten Block teleportiert.")
            }
        }
    }
}