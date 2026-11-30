package dev.slne.surf.core.paper.essentials.command

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.builder.buildItem
import dev.slne.surf.api.paper.builder.displayName
import dev.slne.surf.api.paper.builder.meta
import dev.slne.surf.core.paper.essentials.plugin
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment

fun knightCommand() = commandTree("knight") {
    withPermission(EssentialsPermissionRegistry.KNIGHT_COMMAND)
    playerExecutor { player, _ ->
        plugin.launch(plugin.entityDispatcher(player)) {
            player.inventory.setHelmet(buildItem(Material.GOLDEN_HELMET) {
                meta {
                    addEnchant(Enchantment.AQUA_AFFINITY, 10, true)
                    addEnchant(Enchantment.RESPIRATION, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    variableValue("Ritterhelm")
                }
            })

            player.inventory.setChestplate(buildItem(Material.GOLDEN_CHESTPLATE) {
                meta {
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    variableValue("Ritterbrustplatte")
                }
            })

            player.inventory.setLeggings(buildItem(Material.GOLDEN_LEGGINGS) {
                meta {
                    addEnchant(Enchantment.SWIFT_SNEAK, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    variableValue("Ritterhose")
                }
            })

            player.inventory.setBoots(buildItem(Material.GOLDEN_BOOTS) {
                meta {
                    addEnchant(Enchantment.DEPTH_STRIDER, 10, true)
                    addEnchant(Enchantment.PROTECTION, 10, true)
                    isUnbreakable = true
                }

                displayName {
                    variableValue("Ritterschuhe")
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
                    variableValue("Ritters' Klinge")
                }
            })

            player.sendText {
                appendSuccessPrefix()
                success("Du bist nun ein edler Ritter!")
            }
        }
    }
}