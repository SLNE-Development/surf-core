package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.Bukkit

/** `setidletimeout <minutes>` (0 disables the timeout) from any source. */
fun setPlayerIdleTimeoutCommand() = commandTree("setidletimeout") {
    withPermission(CorePermissions.Essentials.PLAYER_IDLE_TIMEOUT_COMMAND)
    integerArgument("minutes", min = 0) {
        anyExecutor { executor, args ->
            val minutes: Int by args

            Bukkit.setIdleTimeout(minutes)
            executor.sendText {
                appendSuccessPrefix()
                success("Die Inaktivitätszeit wurde auf ")
                variableValue("$minutes Minuten")
                success(" gesetzt.")
            }
        }
    }
}