package dev.slne.surf.core.paper.essentials.command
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
    entitySelectorArgumentOnePlayer("player") {
        withPermission(CorePermissions.Essentials.ECHEST_COMMAND_OTHERS)
        playerExecutor { executor, args ->
            val player: Player by args
            executor.openInventory(player.enderChest)
            executor.sendTranslated("essentials.echest.other", "player" to player.name)
        }
    }
}
