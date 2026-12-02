package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.event.ClickEvent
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
    // The seed stays a plain string: formatted as a number it would get separators and not match.
    executor.sendMessage(
        executor.translate("essentials.seed.message", "world" to world.name, "seed" to world.seed.toString())
            .clickEvent(ClickEvent.copyToClipboard(world.seed.toString()))
            .hoverEvent(executor.translate("essentials.seed.copy-hover"))
    )
}
