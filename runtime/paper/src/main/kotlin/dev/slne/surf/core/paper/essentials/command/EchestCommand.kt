package dev.slne.surf.core.paper.essentials.command
import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.entity.Player

fun echestCommand() = commandTree("echest") {
    withPermission(CorePermissions.Essentials.ECHEST_COMMAND)
    playerExecutor { player, _ ->
        player.openInventory(player.enderChest)
        player.sendTranslated("essentials.echest.self")
    }
    visibleEntitySelectorArgumentOnePlayer("player") {
        withPermission(CorePermissions.Essentials.ECHEST_COMMAND_OTHERS)
        playerExecutor { executor, args ->
            val player: Player by args
            // The ender chest is read on the target's thread, the window opens on the executor's.
            player.runOwned { target ->
                val enderChest = target.enderChest
                executor.runOwned {
                    it.openInventory(enderChest)
                    it.sendTranslated("essentials.echest.other", "player" to target.name)
                }
            }
        }
    }
}
