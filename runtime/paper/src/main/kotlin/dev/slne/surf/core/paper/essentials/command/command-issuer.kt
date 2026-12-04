package dev.slne.surf.core.paper.essentials.command

import org.bukkit.command.CommandSender
import org.bukkit.command.ProxiedCommandSender
import org.bukkit.entity.Entity

/**
 * Whether [target] itself started the command (the caller of `execute as … run`, otherwise the
 * sender), rather than staff or the console acting on it, also through `execute as <target>`.
 * Kept apart from the CommandAPI helpers so it loads without CommandAPI (unit tests).
 */
fun CommandSender.isIssuedBy(target: Entity): Boolean =
    ((this as? ProxiedCommandSender)?.caller ?: this) == target
