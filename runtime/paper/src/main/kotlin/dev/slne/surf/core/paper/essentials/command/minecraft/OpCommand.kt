package dev.slne.surf.core.paper.essentials.command.minecraft

import com.destroystokyo.paper.profile.PlayerProfile
import dev.jorel.commandapi.arguments.PlayerProfileArgument
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.argument
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.core.core.client.i18n.sendTranslated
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
                    executor.sendTranslated("essentials.op.already", "player" to name)
                    continue
                }

                offlinePlayer.isOp = true

                executor.sendTranslated("essentials.op.success", "player" to name)
                offlinePlayer.player?.sendTranslated("essentials.op.target")
            }
        }
    }
}
