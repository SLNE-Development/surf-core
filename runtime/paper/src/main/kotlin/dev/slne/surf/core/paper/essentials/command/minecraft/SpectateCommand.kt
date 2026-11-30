package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOneEntity
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.adventure.sendText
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
            executor.sendError("Du beobachtest gerade niemanden.")
            return@anyExecutor
        }

        player.spectatorTarget = null

        executor.sendText {
            appendSuccessPrefix()
            success("Du beobachtest nun nicht mehr ")
            variableValue(target.name)
            success(".")
        }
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
        executor.sendError("Ein Spieler kann sich nicht selbst beobachten.")
        return
    }

    player.gameMode = GameMode.SPECTATOR
    player.spectatorTarget = target

    if (executor.vanillaSourceCallee() != player) {
        executor.sendText {
            appendSuccessPrefix()
            variableValue(player.name)
            success(" beobachtet nun ")
            variableValue(target.name)
            success(".")
        }
    }

    player.sendText {
        appendSuccessPrefix()
        success("Du beobachtest nun ")
        variableValue(target.name)
        success(".")
    }
}

private fun CommandSender.sourcePlayer(): Player? {
    val player = vanillaSourceCallee() as? Player
    if (player == null) sendError("Bitte gib den Spieler an, der beobachten soll.")
    return player
}

private fun CommandSender.sendError(message: String) = sendText {
    appendErrorPrefix()
    error(message)
}
