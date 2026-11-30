package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.entity.Player

fun suicideCommand() = commandTree("suicide") {
    withPermission(EssentialsPermissionRegistry.SUICIDE_COMMAND)
    playerExecutor { player, _ ->
        player.inventory.clear()
        player.exp = 0.0f
        player.health = 0.0
        player.sendHealthUpdate()

        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest auf tragische Weise getötet!")
        }
    }

    entitySelectorArgumentOnePlayer("player") {
        withPermission(EssentialsPermissionRegistry.SUICIDE_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player by args

            player.inventory.clear()
            player.health = 0.0
            player.sendHealthUpdate()

            player.sendText {
                appendSuccessPrefix()
                success("${executor.name} starb auf tragischer Weise.")
            }
        }
    }
}