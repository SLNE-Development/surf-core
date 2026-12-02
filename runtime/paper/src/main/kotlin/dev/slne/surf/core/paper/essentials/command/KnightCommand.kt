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

/** `/surfcore essentials knight`: equips the golden knight armour and sword. */
fun knightAction() = PaperAdminAction(
    "knight",
    CorePermissions.Essentials.KNIGHT_COMMAND,
    "essentials.admin.help.knight",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        plugin.launch(plugin.entityDispatcher(player)) {
            player.inventory.setHelmet(buildItem(Material.GOLDEN_HELMET) {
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

            player.inventory.setChestplate(buildItem(Material.GOLDEN_CHESTPLATE) {
                meta {
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.chestplate"))
                }
            })

            player.inventory.setLeggings(buildItem(Material.GOLDEN_LEGGINGS) {
                meta {
                    addEnchant(Enchantment.SWIFT_SNEAK, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.leggings"))
                }
            })

            player.inventory.setBoots(buildItem(Material.GOLDEN_BOOTS) {
                meta {
                    addEnchant(Enchantment.DEPTH_STRIDER, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    append(player.translate("essentials.knight.boots"))
                }
            })

            player.inventory.setItem(0, buildItem(Material.GOLDEN_SWORD) {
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
