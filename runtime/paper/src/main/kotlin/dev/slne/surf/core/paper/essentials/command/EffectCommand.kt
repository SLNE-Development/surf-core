package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.command.argument.durationArgument
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import dev.slne.surf.core.paper.essentials.util.util.ticks
import dev.slne.surf.core.paper.essentials.util.util.userContent
import java.time.Duration
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

fun effectCommand() = commandTree("effect") {
    withPermission(EssentialsPermissionRegistry.EFFECT_COMMAND)

    literalArgument("list") {
        playerExecutor { player, _ ->
            if (player.activePotionEffects.isEmpty()) {
                player.sendText {
                    appendErrorPrefix()
                    error("Du hast keine aktiven Effekte.")
                }
                return@playerExecutor
            }

            player.sendText {
                appendInfoPrefix()
                info("Du hast aktuell ")
                variableValue(player.activePotionEffects.size)
                info(" aktive Effekte: ")

                player.activePotionEffects.forEachIndexed { index, effect ->
                    translatable(effect.type.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)

                    if (index < player.activePotionEffects.size - 1) {
                        append {
                            spacer(", ")
                        }
                    }
                }
            }
        }
    }

    literalArgument("give") {
        entitySelectorArgumentManyPlayers("players") {
            potionEffectArgument("effect") {
                durationArgument("duration") {
                    integerArgument("amplifier", optional = true) {
                        booleanArgument("hideParticles", optional = true) {
                            anyExecutor { executor, args ->
                                val players: Collection<Player> by args
                                val effect: PotionEffectType by args
                                val duration: Duration by args
                                val amplifier: Int? by args
                                val hideParticles: Boolean? by args

                                players.forEach {
                                    it.addPotionEffect(
                                        PotionEffect(
                                            effect,
                                            if (duration.isNegative) PotionEffect.INFINITE_DURATION else duration.toMillis()
                                                .ticks(),
                                            amplifier ?: 1,
                                            false,
                                            hideParticles?.not() ?: false
                                        )
                                    )
                                }

                                executor.sendText {
                                    appendSuccessPrefix()
                                    success("Du hast ")
                                    translatable(effect.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                                    success(" für ")
                                    variableValue(duration.userContent())
                                    success(" an ")

                                    if (players.size == 1) {
                                        variableValue(players.firstOrNull()?.name ?: "Unbekannt")
                                    } else {
                                        variableValue("${players.size} Spielern")
                                    }

                                    success(" vergeben.")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    literalArgument("clear") {
        playerExecutor { player, _ ->
            if (player.activePotionEffects.isEmpty()) {
                player.sendText {
                    appendErrorPrefix()
                    error("Du hast keine aktiven Effekte.")
                }
                return@playerExecutor
            }

            player.clearActivePotionEffects()

            player.sendText {
                appendSuccessPrefix()
                success("Du hast alle deine Effekte entfernt.")
            }
        }

        entitySelectorArgumentManyPlayers("players") {
            anyExecutor { executor, args ->
                val players: Collection<Player> by args

                players.forEach {
                    it.clearActivePotionEffects()
                }

                executor.sendText {
                    appendSuccessPrefix()
                    success("Du hast alle Effekte von ")

                    if (players.size == 1) {
                        variableValue(players.firstOrNull()?.name ?: "Unbekannt")
                    } else {
                        variableValue("${players.size} Spielern")
                    }

                    success(" entfernt.")
                }
            }

            potionEffectArgument("effect") {
                anyExecutor { executor, args ->
                    val players: Collection<Player> by args
                    val effect: PotionEffectType by args

                    players.forEach {
                        it.removePotionEffect(effect)
                    }

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Du hast den Effekt ")
                        translatable(effect.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                        success(" von ")

                        if (players.size == 1) {
                            variableValue(players.firstOrNull()?.name ?: "Unbekannt")
                        } else {
                            variableValue("${players.size} Spielern")
                        }

                        success(" entfernt.")
                    }
                }
            }
        }
    }
}