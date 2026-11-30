package dev.slne.surf.core.paper.essentials.command
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.entity.Player

fun echestCommand() = commandTree("echest") {
    withPermission(EssentialsPermissionRegistry.ECHEST_COMMAND)
    playerExecutor { player, _ ->
        player.openInventory(player.enderChest)
        player.sendText {
            appendSuccessPrefix()
            success("Du hast deine Endertruhe geöffnet.")
        }
    }
    entitySelectorArgumentOnePlayer("player") {
        withPermission(EssentialsPermissionRegistry.ECHEST_COMMAND_OTHERS)
        playerExecutor { executor, args ->
            val player: Player by args
            executor.openInventory(player.enderChest)
            executor.sendText {
                appendSuccessPrefix()
                success("Du hast die Endertruhe von ")
                variableValue(player.name)
                success(" geöffnet.")
            }
        }
    }
}