package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.plugin
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.command.ProxiedCommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/*
 * Shared helpers of the essentials commands. Every source vanilla allows (console, command blocks,
 * `execute as … run`) may run them; the "self" of a command is the entity it runs as.
 */

/** The sender the command runs as: the callee of `execute as … run`, otherwise the sender itself. */
fun CommandSender.source(): CommandSender = (this as? ProxiedCommandSender)?.callee ?: this

/** The entity the command runs as, or `null` for the console and command blocks. */
fun CommandSender.sourceEntityOrNull(): Entity? = source() as? Entity

/** The player the command runs as; fails with [CommandMessages.PLAYERS_ONLY] for any other source. */
fun CommandSender.sourcePlayer(): Player = source() as? Player ?: failCommand(CommandMessages.PLAYERS_ONLY)

/** The entity the command runs as; fails for the console and command blocks. */
fun CommandSender.sourceEntity(): Entity =
    sourceEntityOrNull() ?: failCommand("Dieser Befehl muss von einer Entität ausgeführt werden.")

/** The item in the main hand of the source player; fails when the hand is empty. */
fun itemInHand(sender: CommandSender): ItemStack {
    val item = sender.sourcePlayer().inventory.itemInMainHand
    if (item.isEmpty) failCommand("Du musst ein Item in der Hand halten.")
    return item
}

/**
 * The players of the optional `[players]` argument [nodeName], or the source player when it was
 * left out.
 */
fun CommandArguments.playersOrSelf(sender: CommandSender, nodeName: String = "players"): Collection<Player> {
    @Suppress("UNCHECKED_CAST")
    val players = getOptional(nodeName).orElse(null) as Collection<Player>?
    return players ?: listOf(sender.sourcePlayer())
}

/** Whether [targets] is just the entity the command runs as, so a summary would repeat its own message. */
fun CommandSender.targetsOnlySelf(targets: Collection<Entity>): Boolean =
    targets.size == 1 && targets.single() == source()

/**
 * Sends [summary] to the sender unless the only target is the sender itself, which already got the
 * per-target message.
 */
inline fun CommandSender.sendTargetSummary(targets: Collection<Entity>, summary: SurfComponentBuilder.() -> Unit) {
    if (targetsOnlySelf(targets)) return
    sendText(summary)
}

/**
 * Runs [block] on the thread that owns this entity: right away when that is the current one,
 * otherwise through the entity's scheduler (Folia runs other regions on other threads).
 */
fun <T : Entity> T.runOwned(block: (T) -> Unit) {
    if (Bukkit.isOwnedByCurrentRegion(this)) {
        block(this)
    } else {
        scheduler.run(plugin, { block(this) }, null)
    }
}

/** [singular] for one target, [plural] for several ("kann"/"können", "wurde"/"wurden"). */
fun Collection<*>.inflect(singular: String, plural: String) = if (size == 1) singular else plural

/** Appends the name of the only target, or the number of targets with [plural] ("Spieler", "Entitäten"). */
fun SurfComponentBuilder.targets(targets: Collection<Entity>, plural: String = "Spieler") {
    if (targets.size == 1) {
        variableValue(targets.single().name)
    } else {
        variableValue("${targets.size} $plural")
    }
}
