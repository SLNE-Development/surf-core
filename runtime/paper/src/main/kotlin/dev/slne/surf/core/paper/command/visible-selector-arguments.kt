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
 * A selector that only matched hidden players fails with vanilla's own "No player was found" /
 * "No entity was found", exactly like one that matched nothing, so the answer does not reveal them.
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

private fun <T : Entity> one(base: Argument<T>, notFoundKey: String): Argument<T> =
    CustomArgument<T, T>(base) { info ->
        info.currentInput().takeUnless { hiddenFrom(info.sender(), it) } ?: throw notFound(notFoundKey)
    }

private fun <T : Entity> many(base: Argument<*>, allowEmpty: Boolean, notFoundKey: String): Argument<Collection<T>> =
    CustomArgument<Collection<T>, Collection<T>>(base as Argument<Collection<T>>) { info ->
        val visible = visibleTo(info.sender(), info.currentInput())
        // Matching only hidden players looks exactly like matching nothing.
        if (visible.isEmpty() && !allowEmpty) throw notFound(notFoundKey)
        visible
    }

/** Like [EntitySelectorArgument.OnePlayer], without players the sender may not see. */
fun visibleOnePlayerArgument(nodeName: String): Argument<Player> =
    one(EntitySelectorArgument.OnePlayer(nodeName), NO_PLAYER)

/** Like [EntitySelectorArgument.OneEntity], without players the sender may not see. */
fun visibleOneEntityArgument(nodeName: String): Argument<Entity> =
    one(EntitySelectorArgument.OneEntity(nodeName), NO_ENTITY)

/** Like [EntitySelectorArgument.ManyPlayers], without players the sender may not see. */
fun visibleManyPlayersArgument(nodeName: String, allowEmpty: Boolean = true): Argument<Collection<Player>> =
    many(EntitySelectorArgument.ManyPlayers(nodeName, allowEmpty), allowEmpty, NO_PLAYER)

/** Like [EntitySelectorArgument.ManyEntities], without players the sender may not see. */
fun visibleManyEntitiesArgument(nodeName: String, allowEmpty: Boolean = true): Argument<Collection<Entity>> =
    many(EntitySelectorArgument.ManyEntities(nodeName, allowEmpty), allowEmpty, NO_ENTITY)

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
