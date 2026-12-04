package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException
import dev.jorel.commandapi.executors.CommandArguments
import io.papermc.paper.command.brigadier.MessageComponentSerializer
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReferenceArray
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
 * otherwise through the entity's scheduler (Folia runs other regions on other threads). When the
 * entity is gone before its thread runs the block (it left or was removed), nothing runs; see
 * [runOwnedOrElse].
 *
 * A failure thrown by a scheduled [block] never reaches the command, so feedback that depends on
 * the result is sent from inside the block (or use [forEachOwned]).
 */
fun <T : Entity> T.runOwned(block: (T) -> Unit) = runOwnedOrElse(null, block)

/**
 * Runs [block] on the global region thread (world-wide state such as difficulty or game rules):
 * right away when this is that thread (always on Paper), otherwise through its scheduler.
 */
fun runGlobal(block: () -> Unit) {
    if (Bukkit.isGlobalTickThread()) block() else Bukkit.getGlobalRegionScheduler().execute(plugin, block)
}

/** [runOwned] with [retired] for the case that the entity is gone before its thread runs [block]. */
fun <T : Entity> T.runOwnedOrElse(retired: (() -> Unit)?, block: (T) -> Unit) {
    if (Bukkit.isOwnedByCurrentRegion(this)) {
        block(this)
    } else {
        val task = scheduler.run(plugin, { block(this) }, retired?.let { { it() } })
        if (task == null) retired?.invoke()
    }
}

/**
 * Runs [action] for every one of [targets] on the thread that owns it, then hands the targets
 * with their results to [summary] (targets that are gone by then are left out).
 *
 * When this thread owns every target (always on Paper, and on Folia for targets in the sender's
 * region) everything runs right away, so [summary] may fail the command as usual. Otherwise
 * [summary] runs on the thread of the target that finished last, and a failure there (or in
 * [action]) is sent to this sender as an error message.
 */
fun <T : Entity, R> CommandSender.forEachOwned(
    targets: Collection<T>,
    action: (T) -> R,
    summary: (List<Pair<T, R>>) -> Unit,
) {
    val list = targets.toList()
    if (list.all { Bukkit.isOwnedByCurrentRegion(it) }) {
        summary(list.map { it to action(it) })
        return
    }

    val outcomes = AtomicReferenceArray<Any?>(list.size)
    val remaining = AtomicInteger(list.size)

    fun finish() {
        if (remaining.decrementAndGet() != 0) return
        val results = list.indices.mapNotNull { index ->
            val outcome = outcomes.get(index) as Outcome? ?: return@mapNotNull null
            @Suppress("UNCHECKED_CAST")
            list[index] to outcome.value as R
        }
        sendingFailures { summary(results) }
    }

    list.forEachIndexed { index, target ->
        val task = target.scheduler.run(plugin, {
            try {
                sendingFailures { outcomes.set(index, Outcome(action(target))) }
            } finally {
                finish()
            }
        }, { finish() })
        if (task == null) finish()
    }
}

private class Outcome(val value: Any?)

/** Runs [block] outside a command; a command failure it throws is sent to this sender instead. */
fun CommandSender.sendingFailures(block: () -> Unit) {
    try {
        block()
    } catch (e: WrapperCommandSyntaxException) {
        sendMessage(MessageComponentSerializer.message().deserialize(e.rawMessage))
    }
}
