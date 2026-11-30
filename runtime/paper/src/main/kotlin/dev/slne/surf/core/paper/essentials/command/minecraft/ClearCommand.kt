package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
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
        if (player == null) {
            executor.sendText {
                appendErrorPrefix()
                error("Dieser Befehl kann ohne Ziel nur von einem Spieler ausgeführt werden.")
            }
            return@anyExecutor
        }

        if (clearItems(player, null, null) == 0) {
            executor.sendText {
                appendErrorPrefix()
                error("Dein Inventar ist bereits leer.")
            }
            return@anyExecutor
        }

        executor.sendText {
            appendSuccessPrefix()
            success("Dein Inventar wurde geleert.")
        }
    }

    entitySelectorArgumentManyPlayers("targets", allowEmpty = false) {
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
    val sourcePlayer = executor.commandSourcePlayer()
    val countOnly = maxCount == 0
    val counts = targets.associateWith { clearItems(it, item, maxCount) }
    val hits = counts.filterValues { it > 0 }
    val misses = counts.filterValues { it == 0 }.keys

    if (!countOnly) {
        for ((player, amount) in hits) {
            if (player == sourcePlayer) continue
            player.sendText {
                appendSuccessPrefix()
                if (item == null && maxCount == null) {
                    success("Dein Inventar wurde geleert.")
                } else {
                    success("Es wurden ")
                    variableValue(amount)
                    success(" Items aus deinem Inventar entfernt.")
                }
            }
        }
    }

    if (hits.isNotEmpty()) {
        executor.sendText {
            when {
                countOnly -> {
                    appendInfoPrefix()
                    info("Es wurden ")
                    variableValue(hits.values.sum())
                    info(" passende Items in den Inventaren von ")
                    variableValue(hits.keys.joinToString(", ") { it.name })
                    info(" gefunden.")
                }

                item == null && maxCount == null -> {
                    appendSuccessPrefix()
                    success("Das Inventar von ")
                    variableValue(hits.keys.joinToString(", ") { it.name })
                    success(" wurde geleert.")
                }

                else -> {
                    appendSuccessPrefix()
                    success("Es wurden ")
                    variableValue(hits.values.sum())
                    success(" Items aus ")
                    variableValue(hits.size)
                    success(" Inventaren entfernt.")
                }
            }
        }
    }

    if (misses.isNotEmpty()) {
        executor.sendText {
            appendErrorPrefix()
            if (item == null) {
                error("Das Inventar von ")
                variableValue(misses.joinToString(", ") { it.name })
                error(" war bereits leer.")
            } else {
                error("In den Inventaren von ")
                variableValue(misses.joinToString(", ") { it.name })
                error(" wurden keine passenden Items gefunden.")
            }
        }
    }
}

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
