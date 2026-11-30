package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.Bukkit

fun changeSlotCommand() = commandTree("changeslot") {
    withPermission(EssentialsPermissionRegistry.CHANGESLOT_COMMAND)
    integerArgument("amount") {
        anyExecutor { executor, args ->
            val amount: Int by args
            Bukkit.getServer().maxPlayers = amount

            executor.sendText {
                appendSuccessPrefix()
                success("Die maximale Spieleranzahl wurde auf ")
                variableValue(amount)
                success(" gesetzt.")
            }
        }
    }
}