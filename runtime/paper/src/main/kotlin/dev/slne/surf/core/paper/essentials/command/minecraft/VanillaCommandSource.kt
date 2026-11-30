package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.command.ProxiedCommandSender
import org.bukkit.entity.Entity

/**
 * The sender a vanilla command would treat as "self": the callee of `execute as … run`, otherwise
 * the sender itself (player, console, command block).
 */
internal fun CommandSender.vanillaSourceCallee(): CommandSender =
    (this as? ProxiedCommandSender)?.callee ?: this

/** The entity a vanilla command would use as `@s`, or `null` for the console and command blocks. */
internal fun CommandSender.vanillaSourceEntity(): Entity? = vanillaSourceCallee() as? Entity

/**
 * The position a vanilla command runs at: the position of `execute … at/positioned`, the entity's
 * location, or the command block's block. `null` for the console.
 */
internal fun CommandSender.vanillaSourceLocation(): Location? = when (this) {
    is NativeProxyCommandSender -> location
    is Entity -> location
    is BlockCommandSender -> block.location
    is ProxiedCommandSender -> callee.vanillaSourceLocation() ?: caller.vanillaSourceLocation()
    else -> null
}

/** The world a vanilla command runs in; the default world for the console. */
internal fun CommandSender.vanillaSourceWorld(): World =
    vanillaSourceLocation()?.world ?: Bukkit.getWorlds().first()
