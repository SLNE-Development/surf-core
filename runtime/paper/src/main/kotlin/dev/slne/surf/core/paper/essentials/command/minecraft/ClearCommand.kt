package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.forEachOwned
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.util.function.Predicate

/**
 * `clear [<targets>] [<item>] [<maxCount>]` like vanilla: without `item` every item is removed,
 * `maxCount` limits the removed items per player and `maxCount 0` only counts the matching items.
 */
fun clearCommand() = commandTree("clear") {
    withPermission(CorePermissions.Essentials.CLEAR_COMMAND)
    anyExecutor { executor, _ ->
        val player = executor.commandSourcePlayer()
            ?: executor.failTranslated("essentials.clear.no-target")

        executor.forEachOwned(listOf(player), { clearItems(it, null, null) }) { results ->
            if (results.sumOf { it.second } == 0) executor.failTranslated("essentials.clear.already-empty")
            executor.sendTranslated("essentials.clear.cleared")
        }
    }

    visibleEntitySelectorArgumentManyPlayers("targets", allowEmpty = false) {
        withPermission(CorePermissions.Essentials.CLEAR_COMMAND_OTHERS)
        clearExecutor()

        itemStackPredicateArgument("item") {
            clearExecutor()

            integerArgument("maxCount", min = 0) {
                clearExecutor()
            }
        }
    }
}

private fun Argument<*>.clearExecutor() = anyExecutor { executor, args ->
    val targets: Collection<Player> by args
    @Suppress("UNCHECKED_CAST")
    val item = args.getOptional("item").orElse(null) as Predicate<ItemStack>?
    val maxCount = args.getOptional("maxCount").orElse(null) as Int?
    clearTargets(executor, targets, item, maxCount)
}

private fun clearTargets(
    executor: CommandSender,
    targets: Collection<Player>,
    item: Predicate<ItemStack>?,
    maxCount: Int?,
) {
    executor.forEachOwned(targets, { clearItems(it, item, maxCount) }) { results ->
        sendClearSummary(executor, results.toMap(), item, maxCount)
    }
}

private fun sendClearSummary(
    executor: CommandSender,
    counts: Map<Player, Int>,
    item: Predicate<ItemStack>?,
    maxCount: Int?,
) {
    val sourcePlayer = executor.commandSourcePlayer()
    val countOnly = maxCount == 0
    val hits = counts.filterValues { it > 0 }
    val misses = counts.filterValues { it == 0 }.keys

    if (!countOnly) {
        for ((player, amount) in hits) {
            if (player == sourcePlayer) continue
            if (item == null && maxCount == null) {
                player.sendTranslated("essentials.clear.cleared")
            } else {
                player.sendTranslated("essentials.clear.removed-target", "amount" to amount)
            }
        }
    }

    if (hits.isNotEmpty()) {
        val players = playerList(hits.keys)
        when {
            countOnly -> executor.sendTranslated(
                "essentials.clear.counted",
                "amount" to hits.values.sum(),
                "players" to players,
            )

            item == null && maxCount == null -> executor.sendTranslated("essentials.clear.cleared-others", "players" to players)

            else -> executor.sendTranslated(
                "essentials.clear.removed",
                "amount" to hits.values.sum(),
                "inventories" to hits.size,
            )
        }
    }

    if (misses.isNotEmpty()) {
        executor.sendTranslated(
            if (item == null) "essentials.clear.already-empty-others" else "essentials.clear.no-matches",
            "players" to playerList(misses),
        )
    }
}

/** The names of [players] in the variable colour, separated by commas. */
private fun playerList(players: Collection<Player>): Component =
    players.joinToComponent { Component.text(it.name, Colors.VARIABLE_VALUE) }

/**
 * Removes (or with [maxCount] 0 only counts) the items of [player] matching [item] (every item
 * when null) from the inventory, armor, offhand and cursor, at most [maxCount] when given.
 * Returns the number of removed or counted items.
 */
private fun clearItems(player: Player, item: Predicate<ItemStack>?, maxCount: Int?): Int {
    fun matches(stack: ItemStack?) = stack != null && !stack.isEmpty && (item == null || item.test(stack))

    val inventory = player.inventory
    val slots = (0 until inventory.size).filter { matches(inventory.getItem(it)) }
    val cursor = player.itemOnCursor.takeIf { matches(it) }
    val amounts = slots.map { inventory.getItem(it)!!.amount } + listOfNotNull(cursor?.amount)

    if (maxCount == 0) return amounts.sum()

    val removals = clearRemovalPlan(amounts, maxCount)
    slots.forEachIndexed { index, slot ->
        inventory.setItem(slot, inventory.getItem(slot)!!.reduced(removals[index]))
    }
    if (cursor != null) {
        player.setItemOnCursor(cursor.reduced(removals.last()))
    }
    return removals.sum()
}

private fun ItemStack.reduced(by: Int): ItemStack? = when {
    by <= 0 -> this
    by >= amount -> null
    else -> clone().also { it.amount = amount - by }
}

/**
 * How many items to take from each stack of [stackAmounts]: everything without [maxCount],
 * otherwise stack by stack until [maxCount] items are taken (vanilla `clear … <maxCount>`).
 * `maxCount` 0 takes nothing (count only).
 */
internal fun clearRemovalPlan(stackAmounts: List<Int>, maxCount: Int?): List<Int> {
    if (maxCount == null) return stackAmounts
    var remaining = maxCount
    return stackAmounts.map { amount ->
        val taken = minOf(amount, remaining)
        remaining -= taken
        taken
    }
}
