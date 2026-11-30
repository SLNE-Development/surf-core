package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.enchantmentArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.meta.ItemMeta

private const val MAX_ENCHANTMENT_LEVEL = 255

/**
 * `/surfcore essentials itemedit displayname <name>`, `… lore <line> <text>`,
 * `… enchant <enchantment> <level>`: edits the item in the main hand.
 */
fun itemEditAction() = PaperAdminAction(
    "itemedit",
    CorePermissions.Essentials.ITEM_EDIT_COMMAND,
    "Bearbeitet das Item in der Hand",
    "displayname <name> | lore <line> <text> | enchant <enchantment> <level>",
) {
    subcommand("displayname") {
        withPermission(CorePermissions.Essentials.ITEM_EDIT_COMMAND_NAME)
        greedyStringArgument("name")

        anyExecutor { sender, args ->
            val name: String by args
            val player = sender.sourcePlayer()
            val itemInHand = itemInHand(sender)
            val displayName = miniMessage.deserialize(name)

            itemInHand.editMeta(ItemMeta::class.java) {
                it.displayName(displayName.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE))
            }

            player.sendText {
                appendSuccessPrefix()
                success("Der Name des Items wurde zu ")
                append(displayName)
                success(" geändert.")
            }
        }
    }

    subcommand("lore") {
        withPermission(CorePermissions.Essentials.ITEM_EDIT_COMMAND_LORE)
        integerArgument("line", min = 0)
        greedyStringArgument("text")

        anyExecutor { sender, args ->
            val line: Int by args
            val text: String by args
            val player = sender.sourcePlayer()
            val itemInHand = itemInHand(sender)
            val loreLine = miniMessage.deserialize(text)

            itemInHand.editMeta(ItemMeta::class.java) {
                val lore = it.lore()?.toMutableList() ?: mutableListOf()
                lore.add(line.coerceIn(0, lore.size), loreLine)
                it.lore(lore)
            }

            player.sendText {
                appendSuccessPrefix()
                success("Die Lore-Zeile ")
                variableValue(line)
                success(" des Items wurde zu ")
                append(loreLine)
                success(" geändert.")
            }
        }
    }

    subcommand("enchant") {
        withPermission(CorePermissions.Essentials.ITEM_EDIT_COMMAND_ENCHANT)
        enchantmentArgument("enchantment")
        integerArgument("level", min = 1, max = MAX_ENCHANTMENT_LEVEL)

        anyExecutor { sender, args ->
            val enchantment: Enchantment by args
            val level: Int by args
            val player = sender.sourcePlayer()
            val itemInHand = itemInHand(sender)

            itemInHand.editMeta(ItemMeta::class.java) {
                it.addEnchant(enchantment, level, true)
            }

            player.sendText {
                appendSuccessPrefix()
                success("Die Verzauberung ")
                variableValue(enchantment.key.key)
                success(" mit der Stufe ")
                variableValue(level.toString())
                success(" wurde zum Item hinzugefügt.")
            }
        }
    }
}
