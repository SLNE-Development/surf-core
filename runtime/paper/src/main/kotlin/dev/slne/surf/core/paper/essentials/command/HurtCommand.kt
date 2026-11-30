package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.entity.Player

fun hurtCommand() = commandTree("hurt") {
    withAliases("damage")
    withPermission(EssentialsPermissionRegistry.HURT_COMMAND)
    entitySelectorArgumentOnePlayer("player") {
        doubleArgument("damage") {
            anyExecutor { executor, args ->
                val player: Player by args
                val damage: Double by args

                player.damage(damage)

                executor.sendText {
                    appendSuccessPrefix()
                    success("Du hast ")
                    variableValue(player.name)
                    success(" ")
                    variableValue("${damage}x")
                    success(" geschlagen.")
                }
            }
        }
    }
}