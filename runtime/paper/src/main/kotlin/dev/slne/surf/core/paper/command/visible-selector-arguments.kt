@file:Suppress("UNCHECKED_CAST")

package dev.slne.surf.core.paper.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.EntitySelectorArgument
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.paper.vanish.util.maySee
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.command.ProxiedCommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/*
 * Entity selectors (`@a`, `@p`, `@e[…]` or a player name) that leave out the players the sender may
 * not see (vanish, see CommandSender.maySee). Vanilla resolves a selector, a plain name included,
 * without asking who may see whom, so a vanished player could be found, targeted and named through
 * any of them. These are used instead of CommandAPI's entitySelectorArgument… everywhere on Paper;
 * they keep the node name and the value type, so `val target: Player by args` works unchanged.
 *
 * Hidden players are taken out of the pool before the selector's sort and limit decide (`@p`, `@r`,
 * `@n`, `limit=…`): when vanilla picked a hidden player, the selector is resolved again with
 * `name=!"<hidden>"` appended for each hidden player it picked ([resolveVisible]), so `@r` picks
 * another visible player and `@a[limit=3]` still returns three. A selector that only matched hidden
 * players fails with vanilla's own "No player was found" / "No entity was found", exactly like one
 * that matched nothing, so the answer does not reveal them.
 *
 * Limits: an entity named exactly like a hidden player is left out with them on that re-resolution,
 * and a selector with a positive `name=` cannot take a negated one (it can only have matched that
 * one player anyway); if resolving again fails, the hidden players are just dropped from the first
 * result.
 */

private const val NO_PLAYER = "argument.entity.notfound.player"
private const val NO_ENTITY = "argument.entity.notfound.entity"

/**
 * Whether [entity] is a player [sender] may not see. For `execute as …` the one who typed the
 * command (the caller) decides, not the entity it runs as.
 */
internal fun hiddenFrom(
    sender: CommandSender,
    entity: Any?,
    visibility: PlayerVisibility = PlayerVisibility.network,
): Boolean {
    if (entity !is Player) return false
    val viewer = (sender as? ProxiedCommandSender)?.caller ?: sender
    return !viewer.maySee(entity.uniqueId, visibility)
}

/** [entities] without the players [sender] may not see. */
internal fun <T> visibleTo(
    sender: CommandSender,
    entities: Collection<T>,
    visibility: PlayerVisibility = PlayerVisibility.network,
): List<T> = entities.filterNot { hiddenFrom(sender, it, visibility) }

private fun notFound(key: String) =
    CustomArgument.CustomArgumentException.fromAdventureComponent(Component.translatable(key))

/** How often [resolveVisible] resolves a selector again at most, a bound for the worst case. */
private const val MAX_RESOLUTIONS = 16

/**
 * The entities [input] selects for [isHidden]'s viewer, as if the hidden players did not exist:
 * [resolved] is what vanilla selected; when it contains hidden players and [input] is a selector
 * (`@…`), the selector is resolved again through [resolve] without them ([excludingNames]), so
 * vanilla's sort and limit only choose among the others. A plain name or uuid has nothing else to
 * choose from and just loses its hidden player. Never returns a hidden player.
 */
internal fun <T> resolveVisible(
    input: String,
    resolved: List<T>,
    isHidden: (T) -> Boolean,
    nameOf: (T) -> String,
    resolve: (String) -> List<T>,
): List<T> {
    if (resolved.none(isHidden)) return resolved
    if (!input.trimStart().startsWith("@")) return resolved.filterNot(isHidden)

    val excluded = linkedSetOf<String>()
    var result = resolved
    repeat(MAX_RESOLUTIONS) {
        val hidden = result.filter(isHidden)
        if (hidden.isEmpty()) return result
        // A hidden player excluded before and still selected: the names do not work for this selector.
        if (!excluded.addAll(hidden.map(nameOf))) return result.filterNot(isHidden)
        result = runCatching { resolve(excludingNames(input, excluded)) }.getOrElse { return result.filterNot(isHidden) }
    }
    return result.filterNot(isHidden)
}

/**
 * [selector] (`@a`, `@e[type=player]`, …) with a `name=!"…"` option for each of [names] added.
 */
internal fun excludingNames(selector: String, names: Collection<String>): String {
    val trimmed = selector.trim()
    val options = names.joinToString(",") { name ->
        "name=!\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
    if (names.isEmpty()) return trimmed
    // `@x` alone or `@x[…]`
    if (trimmed.length == 2) return "$trimmed[$options]"
    if (trimmed[2] != '[' || !trimmed.endsWith(']')) return trimmed
    val inner = trimmed.substring(3, trimmed.length - 1).trim()
    val head = trimmed.substring(0, 2)
    return if (inner.isEmpty()) "$head[$options]" else "$head[$inner,$options]"
}

/** Resolves [selector] again for [sender] like vanilla did, keeping only entities of [type]. */
private fun <T : Entity> reselect(sender: CommandSender, selector: String, type: Class<T>): List<T> =
    Bukkit.selectEntities(sender, selector).filterIsInstance(type)

private fun <T : Entity> visible(info: CustomArgument.CustomArgumentInfo<*>, resolved: List<T>, type: Class<T>): List<T> =
    resolveVisible(
        input = info.input(),
        resolved = resolved,
        isHidden = { hiddenFrom(info.sender(), it) },
        nameOf = { it.name },
        resolve = { reselect(info.sender(), it, type) },
    )

private fun <T : Entity> one(base: Argument<T>, type: Class<T>, notFoundKey: String): Argument<T> =
    CustomArgument<T, T>(base) { info ->
        visible(info, listOf(info.currentInput()), type).firstOrNull() ?: throw notFound(notFoundKey)
    }

private fun <T : Entity> many(base: Argument<*>, type: Class<T>, allowEmpty: Boolean, notFoundKey: String): Argument<Collection<T>> =
    CustomArgument<Collection<T>, Collection<T>>(base as Argument<Collection<T>>) { info ->
        val visible = visible(info, info.currentInput().toList(), type)
        // Matching only hidden players looks exactly like matching nothing.
        if (visible.isEmpty() && !allowEmpty) throw notFound(notFoundKey)
        visible
    }

/** Like [EntitySelectorArgument.OnePlayer], without players the sender may not see. */
fun visibleOnePlayerArgument(nodeName: String): Argument<Player> =
    one(EntitySelectorArgument.OnePlayer(nodeName), Player::class.java, NO_PLAYER)

/** Like [EntitySelectorArgument.OneEntity], without players the sender may not see. */
fun visibleOneEntityArgument(nodeName: String): Argument<Entity> =
    one(EntitySelectorArgument.OneEntity(nodeName), Entity::class.java, NO_ENTITY)

/** Like [EntitySelectorArgument.ManyPlayers], without players the sender may not see. */
fun visibleManyPlayersArgument(nodeName: String, allowEmpty: Boolean = true): Argument<Collection<Player>> =
    many(EntitySelectorArgument.ManyPlayers(nodeName, allowEmpty), Player::class.java, allowEmpty, NO_PLAYER)

/** Like [EntitySelectorArgument.ManyEntities], without players the sender may not see. */
fun visibleManyEntitiesArgument(nodeName: String, allowEmpty: Boolean = true): Argument<Collection<Entity>> =
    many(EntitySelectorArgument.ManyEntities(nodeName, allowEmpty), Entity::class.java, allowEmpty, NO_ENTITY)

// ---- Kotlin DSL, mirroring dev.jorel.commandapi.kotlindsl.entitySelectorArgument… ----------------

inline fun CommandTree.visibleEntitySelectorArgumentOneEntity(nodeName: String, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandTree =
    then(visibleOneEntityArgument(nodeName).setOptional(optional).apply(block))

inline fun CommandTree.visibleEntitySelectorArgumentManyEntities(nodeName: String, allowEmpty: Boolean = true, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandTree =
    then(visibleManyEntitiesArgument(nodeName, allowEmpty).setOptional(optional).apply(block))

inline fun CommandTree.visibleEntitySelectorArgumentOnePlayer(nodeName: String, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandTree =
    then(visibleOnePlayerArgument(nodeName).setOptional(optional).apply(block))

inline fun CommandTree.visibleEntitySelectorArgumentManyPlayers(nodeName: String, allowEmpty: Boolean = true, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandTree =
    then(visibleManyPlayersArgument(nodeName, allowEmpty).setOptional(optional).apply(block))

inline fun Argument<*>.visibleEntitySelectorArgumentOneEntity(nodeName: String, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): Argument<*> =
    then(visibleOneEntityArgument(nodeName).setOptional(optional).apply(block))

inline fun Argument<*>.visibleEntitySelectorArgumentManyEntities(nodeName: String, allowEmpty: Boolean = true, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): Argument<*> =
    then(visibleManyEntitiesArgument(nodeName, allowEmpty).setOptional(optional).apply(block))

inline fun Argument<*>.visibleEntitySelectorArgumentOnePlayer(nodeName: String, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): Argument<*> =
    then(visibleOnePlayerArgument(nodeName).setOptional(optional).apply(block))

inline fun Argument<*>.visibleEntitySelectorArgumentManyPlayers(nodeName: String, allowEmpty: Boolean = true, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): Argument<*> =
    then(visibleManyPlayersArgument(nodeName, allowEmpty).setOptional(optional).apply(block))

inline fun CommandAPICommand.visibleEntitySelectorArgumentOneEntity(nodeName: String, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandAPICommand =
    withArguments(visibleOneEntityArgument(nodeName).setOptional(optional).apply(block))

inline fun CommandAPICommand.visibleEntitySelectorArgumentManyEntities(nodeName: String, allowEmpty: Boolean = true, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandAPICommand =
    withArguments(visibleManyEntitiesArgument(nodeName, allowEmpty).setOptional(optional).apply(block))

inline fun CommandAPICommand.visibleEntitySelectorArgumentOnePlayer(nodeName: String, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandAPICommand =
    withArguments(visibleOnePlayerArgument(nodeName).setOptional(optional).apply(block))

inline fun CommandAPICommand.visibleEntitySelectorArgumentManyPlayers(nodeName: String, allowEmpty: Boolean = true, optional: Boolean = false, block: Argument<*>.() -> Unit = {}): CommandAPICommand =
    withArguments(visibleManyPlayersArgument(nodeName, allowEmpty).setOptional(optional).apply(block))
