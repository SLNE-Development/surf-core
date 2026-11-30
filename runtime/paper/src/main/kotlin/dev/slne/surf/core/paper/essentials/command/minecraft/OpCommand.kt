package dev.slne.surf.core.paper.essentials.command.minecraft

import com.destroystokyo.paper.profile.PlayerProfile
import dev.jorel.commandapi.arguments.PlayerProfileArgument
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.argument
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.Bukkit

/** `op <targets: game_profile>`: several players, offline players included, like vanilla. */
fun opCommand() = commandTree("op") {
    withPermission(CorePermissions.Essentials.OP_COMMAND)
    argument(PlayerProfileArgument("targets")) {
        anyExecutor { executor, args ->
            val targets: List<PlayerProfile> by args

            for (profile in targets) {
                val id = profile.id ?: continue
                val name = profile.name ?: id.toString()
                val offlinePlayer = Bukkit.getOfflinePlayer(id)

                if (offlinePlayer.isOp) {
                    executor.sendText {
                        appendErrorPrefix()
                        error("Der Spieler ")
                        variableValue(name)
                        error(" ist bereits ein Operator.")
                    }
                    continue
                }

                offlinePlayer.isOp = true

                executor.sendText {
                    appendSuccessPrefix()
                    variableValue(name)
                    success(" ist nun ein Operator.")
                }

                offlinePlayer.player?.sendText {
                    appendInfoPrefix()
                    info("Du bist nun ein Operator.")
                }
            }
        }
    }
}
