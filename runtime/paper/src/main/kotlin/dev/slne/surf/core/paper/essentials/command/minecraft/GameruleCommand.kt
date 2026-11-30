package dev.slne.surf.core.paper.essentials.command.minecraft

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.command.argument.gameruleArgument
import dev.slne.surf.core.paper.essentials.plugin
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.GameRule
import org.bukkit.World

fun gameRuleCommand() = commandTree("gamerule") {
    withPermission(EssentialsPermissionRegistry.GAMERULE_COMMAND)
    gameruleArgument("gamerule") {
        playerExecutor { player, args ->
            val gamerule: GameRule<Any> by args
            val value = player.world.getGameRuleValue(gamerule)

            player.sendText {
                appendInfoPrefix()
                info("Die Spielregel ")
                translatable(gamerule.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                info(" ist aktuell auf ")
                variableValue(value.toString())
                info(" für die Welt ")
                variableValue(player.world.name)
                info(" gesetzt.")
            }
        }

        stringArgument("value") {
            anyExecutor { executor, args ->
                val value: String by args
                val gamerule: GameRule<Any> by args

                val parsedValue = when (gamerule.type) {
                    Integer::class.java -> value.toIntOrNull()
                    java.lang.Boolean::class.java -> value.toBooleanStrictOrNull()
                    else -> null
                } ?: run {
                    executor.sendText {
                        appendErrorPrefix()
                        error("Bitte gebe einen gültigen Wert für die Spielregel an.")
                    }
                    return@anyExecutor
                }

                plugin.launch(plugin.globalRegionDispatcher) {
                    executor.server.worlds.forEach { it.setGameRule(gamerule, parsedValue) }

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Die Spielregel ")
                        translatable(gamerule.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                        success(" wurde auf ")
                        variableValue(parsedValue.toString())
                        success(" für alle Welten gesetzt.")
                    }
                }
            }

            worldArgument("world") {
                anyExecutor { executor, args ->
                    val value: String by args
                    val gamerule: GameRule<Any> by args
                    val world: World by args

                    val parsedValue = when (gamerule.type) {
                        Integer::class.java -> value.toIntOrNull()
                        java.lang.Boolean::class.java -> value.toBooleanStrictOrNull()
                        else -> null
                    } ?: run {
                        executor.sendText {
                            appendErrorPrefix()
                            error("Bitte gebe einen gültigen Wert für die Spielregel an.")
                        }
                        return@anyExecutor
                    }

                    plugin.launch(plugin.globalRegionDispatcher) {
                        world.setGameRule(gamerule, parsedValue)

                        executor.sendText {
                            appendSuccessPrefix()
                            success("Die Spielregel ")
                            translatable(gamerule.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                            success(" wurde auf ")
                            variableValue(parsedValue.toString())
                            success(" für die Welt ")
                            variableValue(world.name)
                            success(" gesetzt.")
                        }
                    }
                }
            }
        }
    }
}