package dev.slne.surf.core.paper.essentials.command

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.paper.builder.buildItem
import dev.slne.surf.api.paper.builder.displayName
import dev.slne.surf.api.paper.builder.meta
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.plugin
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** `/surfcore essentials knight`: equips the golden knight armour and sword. */
fun knightAction() = PaperAdminAction(
    "knight",
    CorePermissions.Essentials.KNIGHT_COMMAND,
    "essentials.admin.help.knight",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        plugin.launch(plugin.entityDispatcher(player)) {
            player.equipKeeping({ inventory.helmet }, { inventory.setHelmet(it) }, buildItem(Material.GOLDEN_HELMET) {
                meta {
                    addEnchant(Enchantment.AQUA_AFFINITY, 10, true)
                    addEnchant(Enchantment.RESPIRATION, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.helmet"))
                }
            })

            player.equipKeeping({ inventory.chestplate }, { inventory.setChestplate(it) }, buildItem(Material.GOLDEN_CHESTPLATE) {
                meta {
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.chestplate"))
                }
            })

            player.equipKeeping({ inventory.leggings }, { inventory.setLeggings(it) }, buildItem(Material.GOLDEN_LEGGINGS) {
                meta {
                    addEnchant(Enchantment.SWIFT_SNEAK, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.leggings"))
                }
            })

            player.equipKeeping({ inventory.boots }, { inventory.setBoots(it) }, buildItem(Material.GOLDEN_BOOTS) {
                meta {
                    addEnchant(Enchantment.DEPTH_STRIDER, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.boots"))
                }
            })

            player.equipKeeping({ inventory.getItem(0) }, { inventory.setItem(0, it) }, buildItem(Material.GOLDEN_SWORD) {
                meta {
                    addEnchant(Enchantment.FIRE_ASPECT, 10, true)
                    addEnchant(Enchantment.SHARPNESS, 10, true)
                    addEnchant(Enchantment.LOOTING, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.sword"))
                }
            })

            player.sendTranslated("essentials.knight.equipped")
        }
    }
}

/**
 * Puts [item] into a slot (read with [current], written with [set]); an item that was there is
 * not lost but goes into the inventory, or is dropped when the inventory is full.
 */
private fun Player.equipKeeping(current: Player.() -> ItemStack?, set: Player.(ItemStack) -> Unit, item: ItemStack) {
    val previous = current()
    set(item)
    if (previous == null || previous.isEmpty) return
    inventory.addItem(previous).values.forEach { world.dropItem(location, it) }
}
