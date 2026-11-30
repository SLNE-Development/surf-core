package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.clickCopiesToClipboard
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.World
import org.bukkit.command.CommandSender

/** `seed [<world>]` from any source; without a world it uses the source's world (console: main world). */
fun seedCommand() = commandTree("seed") {
    withPermission(CorePermissions.Essentials.SEED_COMMAND)
    anyExecutor { executor, _ ->
        sendSeed(executor, executor.commandSourceWorld())
    }
    worldArgument("world") {
        anyExecutor { executor, args ->
            val world: World by args
            sendSeed(executor, world)
        }
    }
}

private fun sendSeed(executor: CommandSender, world: World) {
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
