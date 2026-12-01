package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.plugin
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.command.ProxiedCommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import net.kyori.adventure.text.Component

/*
 * Shared helpers of the essentials commands. Every source vanilla allows (console, command blocks,
 * `execute as … run`) may run them; the "self" of a command is the entity it runs as.
 */

/** The sender the command runs as: the callee of `execute as … run`, otherwise the sender itself. */
fun CommandSender.source(): CommandSender = (this as? ProxiedCommandSender)?.callee ?: this

/** The entity the command runs as, or `null` for the console and command blocks. */
fun CommandSender.sourceEntityOrNull(): Entity? = source() as? Entity

/** The player the command runs as; fails with `essentials.common.players-only` for any other source. */
fun CommandSender.sourcePlayer(): Player =
    source() as? Player ?: failCommand(translate("essentials.common.players-only"))

/** The entity the command runs as; fails for the console and command blocks. */
fun CommandSender.sourceEntity(): Entity =
    sourceEntityOrNull() ?: failCommand(translate("essentials.common.entities-only"))

/** The item in the main hand of the source player; fails when the hand is empty. */
fun itemInHand(sender: CommandSender): ItemStack {
    val item = sender.sourcePlayer().inventory.itemInMainHand
    if (item.isEmpty) failCommand(sender.translate("essentials.common.no-item-in-hand"))
    return item
}

/** Fails the command with [key] rendered in the language of this sender. */
fun CommandSender.failTranslated(key: String, vararg placeholders: Pair<String, Any?>): Nothing =
    failCommand(translate(key, *placeholders))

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
 * Sends [key] to the sender unless the only target is the sender itself, which already got the
 * per-target message. The text gets the placeholders `targets` (see [targetsComponent]) and
 * `count` (the number of targets, for plurals such as `{count, plural, one {wurde} other {wurden}}`)
 * besides [placeholders].
 */
fun CommandSender.sendTargetSummary(
    targets: Collection<Entity>,
    key: String,
    vararg placeholders: Pair<String, Any?>,
    noun: TargetNoun = TargetNoun.PLAYERS,
) {
    if (targetsOnlySelf(targets)) return
    sendTranslated(key, *targetPlaceholders(language(), targets, noun), *placeholders)
}

/** The placeholders `targets` and `count` of [targets] for a text in [language]. */
fun targetPlaceholders(language: String, targets: Collection<Entity>, noun: TargetNoun = TargetNoun.PLAYERS) =
    arrayOf<Pair<String, Any?>>("targets" to targetsComponent(language, targets, noun), "count" to targets.size)

/** How several targets are named in a message ("3 Spieler", "3 Entitäten"). */
enum class TargetNoun(val key: String) {
    PLAYERS("essentials.common.targets.players"),
    ENTITIES("essentials.common.targets.entities"),
}

/**
 * The name of the only target in the variable colour, or the number of targets with [noun]
 * ("3 Spieler") in [language].
 */
fun targetsComponent(language: String, targets: Collection<Entity>, noun: TargetNoun = TargetNoun.PLAYERS): Component =
    if (targets.size == 1) {
        Component.text(targets.single().name, Colors.VARIABLE_VALUE)
    } else {
        SurfTranslations.translate(language, noun.key, "count" to targets.size)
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
