package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.worldArgument
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.World
import org.bukkit.event.player.PlayerTeleportEvent

fun spawnCommand() = commandTree("spawn") {
    withPermission(CorePermissions.Essentials.SPAWN_COMMAND)
    playerExecutor { player, _ ->
        player.sendTranslated("essentials.spawn.teleporting")

        player.teleportAsync(player.world.spawnLocation, PlayerTeleportEvent.TeleportCause.COMMAND)
            .thenRun {
                player.sendTranslated("essentials.spawn.teleported")
            }
    }

    worldArgument("world") {
        withPermission(CorePermissions.Essentials.SPAWN_COMMAND_WORLD)
        playerExecutor { player, args ->
            val world: World by args

            player.sendTranslated("essentials.spawn.teleporting-world", "world" to world.name)

            player.teleportAsync(world.spawnLocation, PlayerTeleportEvent.TeleportCause.COMMAND)
                .thenRun {
                    player.sendTranslated("essentials.spawn.teleported-world", "world" to world.name)
                }
        }
    }
}
