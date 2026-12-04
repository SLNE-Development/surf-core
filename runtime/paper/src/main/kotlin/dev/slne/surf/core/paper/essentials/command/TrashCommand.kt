package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sound
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.sound.Sound
import org.bukkit.Bukkit
import org.bukkit.entity.Player

fun trashCommand() = commandTree("trash") {
    withPermission(CorePermissions.Essentials.TRASH_COMMAND)
    playerExecutor { executor, _ ->
        executor.openInventory(Bukkit.createInventory(executor, 54, executor.translate("essentials.trash.title")))

        executor.sendTranslated("essentials.trash.self")

        executor.playSound(sound {
            source(Sound.Source.UI)
            type(org.bukkit.Sound.BLOCK_BARREL_OPEN)
        }, Sound.Emitter.self())
    }
    visibleEntitySelectorArgumentOnePlayer("player") {
        // Only the <player> branch needs the others node; on the tree it would replace the base node.
        withPermission(CorePermissions.Essentials.TRASH_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player by args

            player.runOwned {
                it.openInventory(Bukkit.createInventory(it, 54, it.translate("essentials.trash.title")))
                it.playSound(sound {
                    source(Sound.Source.UI)
                    type(org.bukkit.Sound.BLOCK_BARREL_OPEN)
                }, Sound.Emitter.self())
            }

            player.sendTranslated("essentials.trash.target", "player" to executor.name)
            executor.sendTranslated("essentials.trash.executor", "player" to player.name)
        }
    }
}
