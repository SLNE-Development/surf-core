package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.command.ProxiedCommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/*
 * Resolves what vanilla calls the command source (entity, position, dimension) from a Bukkit
 * sender, so commands that vanilla allows for any source work from the console, command blocks
 * and `execute as … at … run`.
 */

/** The sender behind a proxied sender (`execute as …`), or the sender itself. */
internal fun CommandSender.commandSourceCallee(): CommandSender =
    (this as? ProxiedCommandSender)?.callee ?: this

/** The entity the command runs as, or null for the console and command blocks. */
internal fun CommandSender.commandSourceEntity(): Entity? = commandSourceCallee() as? Entity

/** The player the command runs as, or null. */
internal fun CommandSender.commandSourcePlayer(): Player? = commandSourceCallee() as? Player

/** The position the command runs at, or null when the source has none (plain console). */
internal fun CommandSender.commandSourceLocation(): Location? = when (this) {
    is NativeProxyCommandSender -> location
    else -> when (val callee = commandSourceCallee()) {
        is Entity -> callee.location
        is BlockCommandSender -> callee.block.location.toCenterLocation()
        // `execute as <non-entity>`: fall back to the position of whoever ran it
        else -> (this as? ProxiedCommandSender)?.caller?.commandSourceLocation()
    }
}

/** The world the command runs in; the main world for a source without a position. */
internal fun CommandSender.commandSourceWorld(): World =
    (this as? NativeProxyCommandSender)?.world
        ?: commandSourceLocation()?.world
        ?: Bukkit.getWorlds().first()
