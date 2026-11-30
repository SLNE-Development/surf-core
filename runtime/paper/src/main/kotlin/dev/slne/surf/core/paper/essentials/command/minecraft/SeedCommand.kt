package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.clickCopiesToClipboard
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.World

fun seedCommand() = commandTree("seed") {
    withPermission(EssentialsPermissionRegistry.SEED_COMMAND)
    playerExecutor { player, _ ->
        val world = player.world
        player.sendText {
            appendInfoPrefix()
            info("Der Ursprungswert der Welt ")
            variableValue(world.name)
            info(" ist ")
            variableValue(world.seed)
            info(".")
            clickCopiesToClipboard(world.seed.toString())
            hoverEvent(buildText {
                info("Klicke, um den Seed zu kopieren.".toSmallCaps())
            })
        }
    }
    worldArgument("world") {
        anyExecutor { executor, args ->
            val world: World by args

            executor.sendText {
                appendInfoPrefix()
                info("Der Ursprungswert der Welt ")
                variableValue(world.name)
                info(" ist ")
                variableValue(world.seed)
                info(".")
                clickCopiesToClipboard(world.seed.toString())
                hoverEvent(buildText {
                    info("Klicke, um den Seed zu kopieren.".toSmallCaps())
                })
            }
        }
    }
}