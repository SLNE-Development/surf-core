package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.plugin
import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.Bukkit
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

fun hatCommand() = commandTree("hat") {
    withPermission(CorePermissions.Essentials.HAT_COMMAND)
    playerExecutor { player, _ -> swapOwnHat(player) }
    visibleEntitySelectorArgumentOnePlayer("player") {
        withPermission(CorePermissions.Essentials.HAT_COMMAND_OTHERS)
        playerExecutor { executor, args ->
            val player: Player by args
            if (player == executor) {
                swapOwnHat(executor)
                return@playerExecutor
            }
            val bypass = executor.hasPermission(CorePermissions.Essentials.HAT_COMMAND_BYPASS)

            // The executor's item goes on the target's head, the target's old helmet into the
            // executor's hand (the target's own hand is left alone). Each inventory is changed on
            // its owner's thread: the item leaves the executor's hand first and comes back when
            // the swap cannot happen, so it is never in two places.
            val itemInHand = executor.inventory.itemInMainHand
            executor.inventory.setItemInMainHand(null)

            val giveBack = { item: ItemStack? ->
                executor.runOwnedOrElse({ dropFor(executor, item) }) { it.giveToHand(item) }
            }

            player.runOwnedOrElse({ giveBack(itemInHand) }) { target ->
                val helmet = target.inventory.helmet
                if (!bypass && helmet.isPreventArmorChange()) {
                    giveBack(itemInHand)
                    executor.sendTranslated("essentials.hat.locked-other", "player" to target.name)
                    return@runOwnedOrElse
                }

                target.inventory.setHelmet(itemInHand)
                giveBack(helmet)

                if (itemInHand.type.isAir) {
                    executor.sendTranslated("essentials.hat.removed-executor", "player" to target.name)
                    target.sendTranslated("essentials.hat.removed-target")
                } else {
                    executor.sendTranslated("essentials.hat.set-executor", "player" to target.name)
                    target.sendTranslated("essentials.hat.set-target")
                }
            }
        }
    }
}

/** `/hat`: swaps the item in the hand of [player] with their helmet. */
private fun swapOwnHat(player: Player) {
    val itemInHand = player.inventory.itemInMainHand
    val helmet = player.inventory.helmet

    if (!player.hasPermission(CorePermissions.Essentials.HAT_COMMAND_BYPASS)) {
        if (helmet.isPreventArmorChange()) {
            player.failTranslated("essentials.hat.locked-self")
        }
    }

    player.inventory.setHelmet(itemInHand)
    player.inventory.setItemInMainHand(helmet)

    player.sendTranslated(if (itemInHand.type.isAir) "essentials.hat.removed-self" else "essentials.hat.set-self")
}

/** Puts [item] into the (emptied) main hand of this player, or into the inventory if the hand is taken again. */
private fun Player.giveToHand(item: ItemStack?) {
    if (item == null || item.isEmpty) return
    if (inventory.itemInMainHand.isEmpty) {
        inventory.setItemInMainHand(item)
    } else {
        inventory.addItem(item).values.forEach { world.dropItem(location, it) }
    }
}

/** The executor left before the item could come back: it drops where they were last. */
private fun dropFor(player: Player, item: ItemStack?) {
    if (item == null || item.isEmpty) return
    val location = player.location
    Bukkit.getRegionScheduler().run(plugin, location) {
        location.world.dropItem(location, item)
    }
}

@Suppress("UnstableApiUsage")
private fun ItemStack.isPreventArmorChange(): Boolean {
    val enchantments = getData(DataComponentTypes.ENCHANTMENTS) ?: return false
    return enchantments.enchantments().keys.any { it.key() == Enchantment.BINDING_CURSE.key() }
}
