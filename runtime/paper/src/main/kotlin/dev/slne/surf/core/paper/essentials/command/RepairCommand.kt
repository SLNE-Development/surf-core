package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.entity.Player
import org.bukkit.inventory.meta.Damageable

fun repairCommand() = commandTree("repair") {
    withPermission(EssentialsPermissionRegistry.REPAIR_COMMAND)
    playerExecutor { player, _ ->
        val itemInHand = player.inventory.itemInMainHand

        if (itemInHand.isEmpty) {
            player.sendText {
                appendErrorPrefix()
                error("Du musst ein Item in der Hand halten.")
            }
            return@playerExecutor
        }

        itemInHand.editMeta(Damageable::class.java) {
            if (!it.hasDamage()) {
                player.sendText {
                    appendErrorPrefix()
                    error("Das Item in deiner Hand ist nicht beschädigt.")
                }
                return@editMeta
            }

            it.damage = 0

            player.sendText {
                appendSuccessPrefix()
                success("Das Item wurde repariert.")
            }
        }
    }

    entitySelectorArgumentOnePlayer("player") {
        withPermission(EssentialsPermissionRegistry.REPAIR_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player by args
            val itemInHand = player.inventory.itemInMainHand

            if (itemInHand.isEmpty) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Der Spieler muss ein Item in der Hand halten.")
                }
                return@anyExecutor
            }

            itemInHand.editMeta(Damageable::class.java) {
                if (!it.hasDamage()) {
                    executor.sendText {
                        appendErrorPrefix()
                        error("Das Item in der Hand des Spielers ist nicht beschädigt.")
                    }
                    return@editMeta
                }

                it.damage = 0

                executor.sendText {
                    appendSuccessPrefix()
                    success("Das Item wurde repariert.")
                }

                player.sendText {
                    appendSuccessPrefix()
                    success("Dein Item wurde repariert.")
                }
            }
        }
    }
}