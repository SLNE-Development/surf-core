package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOneEntity
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.GameMode
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** `spectate [<target>] [<player>]` like vanilla; essentials switches the player to spectator mode first. */
fun spectateCommand() = commandTree("spectate") {
    withPermission(CorePermissions.Essentials.SPECTATE_COMMAND)
    anyExecutor { executor, _ ->
        val player = executor.sourcePlayer() ?: return@anyExecutor
        val target = player.spectatorTarget ?: run {
            executor.sendTranslated("essentials.spectate.not-spectating")
            return@anyExecutor
        }

        player.spectatorTarget = null

        executor.sendTranslated("essentials.spectate.stopped", "target" to target.name)
    }

    entitySelectorArgumentOneEntity("target") {
        anyExecutor { executor, args ->
            val target: Entity by args
            val player = executor.sourcePlayer() ?: return@anyExecutor
            spectate(executor, player, target)
        }

        entitySelectorArgumentOnePlayer("player") {
            withPermission(CorePermissions.Essentials.SPECTATE_COMMAND_OTHERS)
            anyExecutor { executor, args ->
                val target: Entity by args
                val player: Player by args
                spectate(executor, player, target)
            }
        }
    }
}

private fun spectate(executor: CommandSender, player: Player, target: Entity) {
    if (player == target) {
        executor.sendTranslated("essentials.spectate.self")
        return
    }

    player.gameMode = GameMode.SPECTATOR
    player.spectatorTarget = target

    if (executor.commandSourceCallee() != player) {
        executor.sendTranslated("essentials.spectate.success", "player" to player.name, "target" to target.name)
    }

    player.sendTranslated("essentials.spectate.target", "target" to target.name)
}

private fun CommandSender.sourcePlayer(): Player? {
    val player = commandSourceCallee() as? Player
    if (player == null) sendTranslated("essentials.spectate.no-player")
    return player
}
