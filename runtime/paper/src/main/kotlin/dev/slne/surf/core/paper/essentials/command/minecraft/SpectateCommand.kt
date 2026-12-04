package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOneEntity
import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.runOwned
import dev.slne.surf.core.paper.essentials.service.SpectateService
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/**
 * `spectate [<target>] [<player>]` like vanilla; essentials switches the player to spectator mode
 * first and `spectate` without arguments gives the previous game mode back ([SpectateService]).
 */
fun spectateCommand() = commandTree("spectate") {
    withPermission(CorePermissions.Essentials.SPECTATE_COMMAND)
    anyExecutor { executor, _ ->
        val player = executor.spectatingPlayer()
        val target = player.spectatorTarget
        if (target == null && !SpectateService.isSpectating(player)) {
            executor.failTranslated("essentials.spectate.not-spectating")
        }

        player.runOwned {
            it.spectatorTarget = null
            SpectateService.restore(it)
        }

        if (target != null) executor.sendTranslated("essentials.spectate.stopped", "target" to target.name)
    }

    visibleEntitySelectorArgumentOneEntity("target") {
        anyExecutor { executor, args ->
            val target: Entity by args
            spectate(executor, executor.spectatingPlayer(), target)
        }

        visibleEntitySelectorArgumentOnePlayer("player") {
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
    if (player == target) executor.failTranslated("essentials.spectate.self")

    player.runOwned {
        SpectateService.enterSpectator(it)
        it.spectatorTarget = target
    }

    if (executor.commandSourceCallee() != player) {
        executor.sendTranslated("essentials.spectate.success", "player" to player.name, "target" to target.name)
    }

    player.sendTranslated("essentials.spectate.target", "target" to target.name)
}

/** The player the command runs as; fails with a hint to name the player otherwise. */
private fun CommandSender.spectatingPlayer(): Player =
    commandSourcePlayer() ?: failTranslated("essentials.spectate.no-player")
