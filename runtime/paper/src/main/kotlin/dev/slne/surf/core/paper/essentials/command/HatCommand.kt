package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

fun hatCommand() = commandTree("hat") {
    withPermission(CorePermissions.Essentials.HAT_COMMAND)
    playerExecutor { player, _ ->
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
    entitySelectorArgumentOnePlayer("player") {
        withPermission(CorePermissions.Essentials.HAT_COMMAND_OTHERS)
        playerExecutor { executor, args ->
            val player: Player by args
            val itemInHand = executor.inventory.itemInMainHand
            val helmet = player.inventory.helmet

            if (!executor.hasPermission(CorePermissions.Essentials.HAT_COMMAND_BYPASS)) {
                if (helmet.isPreventArmorChange()) {
                    executor.failTranslated("essentials.hat.locked-other", "player" to player.name)
                }
            }

            // The executor's item goes on the target's head, the target's old helmet into the
            // executor's hand (the target's own hand is left alone).
            player.inventory.setHelmet(itemInHand)
            executor.inventory.setItemInMainHand(helmet)

            if (itemInHand.type.isAir) {
                executor.sendTranslated("essentials.hat.removed-executor", "player" to player.name)
                player.sendTranslated("essentials.hat.removed-target")
            } else {
                executor.sendTranslated("essentials.hat.set-executor", "player" to player.name)
                player.sendTranslated("essentials.hat.set-target")
            }
        }
    }
}

@Suppress("UnstableApiUsage")
private fun ItemStack.isPreventArmorChange(): Boolean {
    val enchantments = getData(DataComponentTypes.ENCHANTMENTS) ?: return false
    return enchantments.enchantments().keys.any { it.key() == Enchantment.BINDING_CURSE.key() }
}
