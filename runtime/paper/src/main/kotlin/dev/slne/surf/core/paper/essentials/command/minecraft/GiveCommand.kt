package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import kotlin.random.Random
import org.bukkit.Sound
import org.bukkit.command.CommandSender
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** Vanilla's upper bound of `give … <count>`: a hundred stacks of the item. */
internal fun maxGiveCount(maxStackSize: Int): Int = maxStackSize * 100

/** Splits [count] items into stack sizes of at most [maxStackSize], as vanilla's `give` does. */
internal fun splitIntoStacks(count: Int, maxStackSize: Int): List<Int> {
    require(maxStackSize > 0) { "maxStackSize must be positive" }
    if (count <= 0) return emptyList()
    return List((count + maxStackSize - 1) / maxStackSize) { index ->
        minOf(maxStackSize, count - index * maxStackSize)
    }
}

/**
 * `give <targets> <item> [<count>]` like vanilla: count 1 up to a hundred stacks, items that do not
 * fit are dropped at the player's feet (no pickup delay, only that player can pick them up).
 */
fun giveCommand() = commandTree("give") {
    withPermission(CorePermissions.Essentials.GIVE_COMMAND)
    entitySelectorArgumentManyPlayers("targets") {
        itemStackArgument("item") {
            anyExecutor { executor, args ->
                val targets: Collection<Player> by args
                val item: ItemStack by args
                give(executor, targets, item, 1)
            }

            integerArgument("count", min = 1) {
                anyExecutor { executor, args ->
                    val targets: Collection<Player> by args
                    val item: ItemStack by args
                    val count: Int by args
                    give(executor, targets, item, count)
                }
            }
        }
    }
}

private fun give(executor: CommandSender, targets: Collection<Player>, item: ItemStack, count: Int) {
    val maxCount = maxGiveCount(item.maxStackSize)
    if (count > maxCount) {
        executor.sendText {
            appendErrorPrefix()
            error("Es können höchstens ")
            variableValue(maxCount)
            error(" Stück von ")
            translatable(item.type.translationKey())
            error(" gegeben werden.")
        }
        return
    }

    targets.forEach { player ->
        var allAdded = true
        for (stackSize in splitIntoStacks(count, item.maxStackSize)) {
            val stack = item.clone().apply { amount = stackSize }
            player.inventory.addItem(stack).values.forEach { leftover ->
                allAdded = false
                player.world.dropItem(player.location, leftover) { drop: Item ->
                    drop.pickupDelay = 0
                    drop.owner = player.uniqueId
                }
            }
        }

        if (allAdded) {
            player.playSound(
                player.location,
                Sound.ENTITY_ITEM_PICKUP,
                0.2f,
                ((Random.nextFloat() - Random.nextFloat()) * 0.7f + 1.0f) * 2.0f
            )
        }

        player.sendText {
            appendSuccessPrefix()
            success("Du hast ")
            variableValue(count.toString())
            success("x ")
            translatable(item.type.translationKey())
            success(" erhalten.")
        }
    }

    executor.sendText {
        appendSuccessPrefix()
        success("Du hast ")
        variableValue(count.toString())
        success("x ")
        translatable(item.type.translationKey())
        success(" an ")
        if (targets.size == 1) {
            variableValue(targets.first().name)
        } else {
            variableValue(targets.size.toString())
            success(" Spieler")
        }
        success(" vergeben.")
    }
}
