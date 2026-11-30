package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.entity.Player

fun deopCommand() = commandTree("deop") {
    withPermission(EssentialsPermissionRegistry.DEOP_COMMAND)
    entitySelectorArgumentOnePlayer("player") {
        anyExecutor { executor, args ->
            val player: Player by args

            if (!player.isOp) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Der Spieler ist kein Operator.")
                }
                return@anyExecutor
            }

            player.isOp = false

            executor.sendText {
                appendSuccessPrefix()
                variableValue(player.name)
                success(" ist nun kein Operator mehr.")
            }

            player.sendText {
                appendInfoPrefix()
                info("Du bist nun kein Operator mehr.")
            }
        }
    }
}