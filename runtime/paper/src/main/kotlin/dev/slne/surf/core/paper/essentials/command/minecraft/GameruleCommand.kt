package dev.slne.surf.core.paper.essentials.command.minecraft

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.util.GameRuleWrapper
import dev.slne.surf.core.paper.plugin
import org.bukkit.GameRule
import org.bukkit.World

/**
 * `gamerule <rule> [<value>]` like vanilla: one literal per rule (bare `keep_inventory` and
 * `minecraft:keep_inventory`), `bool` or `integer` values with the vanilla bounds, the query from
 * any source. Essentials sets the value in every world, or in one with `<value> <world>`.
 */
fun gameRuleCommand() = commandTree("gamerule") {
    withPermission(CorePermissions.Essentials.GAMERULE_COMMAND)

    for (anyRule in GameRuleWrapper.all()) {
        @Suppress("UNCHECKED_CAST")
        val rule = anyRule as GameRule<Any>
        val isBoolean = rule.type == Boolean::class.javaObjectType
        val isInteger = rule.type == Int::class.javaObjectType
        if (!isBoolean && !isInteger) continue

        for (literal in GameRuleWrapper.commandLiterals(rule.key.asString())) {
            literalArgument(literal) {
                anyExecutor { executor, _ ->
                    val world = executor.vanillaSourceWorld()
                    val value = world.getGameRuleValue(rule)

                    executor.sendText {
                        appendInfoPrefix()
                        info("Die Spielregel ")
                        translatable(rule.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                        info(" ist aktuell auf ")
                        variableValue(value.toString())
                        info(" für die Welt ")
                        variableValue(world.name)
                        info(" gesetzt.")
                    }
                }

                val valueBlock: Argument<*>.() -> Unit = {
                    anyExecutor { executor, args ->
                        val value = args["value"] as Any

                        plugin.launch(plugin.globalRegionDispatcher) {
                            executor.server.worlds.forEach { it.setGameRule(rule, value) }

                            executor.sendText {
                                appendSuccessPrefix()
                                success("Die Spielregel ")
                                translatable(rule.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                                success(" wurde auf ")
                                variableValue(value.toString())
                                success(" für alle Welten gesetzt.")
                            }
                        }
                    }

                    worldArgument("world") {
                        anyExecutor { executor, args ->
                            val value = args["value"] as Any
                            val world: World by args

                            plugin.launch(plugin.globalRegionDispatcher) {
                                world.setGameRule(rule, value)

                                executor.sendText {
                                    appendSuccessPrefix()
                                    success("Die Spielregel ")
                                    translatable(rule.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                                    success(" wurde auf ")
                                    variableValue(value.toString())
                                    success(" für die Welt ")
                                    variableValue(world.name)
                                    success(" gesetzt.")
                                }
                            }
                        }
                    }
                }

                if (isBoolean) {
                    booleanArgument("value", block = valueBlock)
                } else {
                    val bounds = GameRuleWrapper.integerBounds(rule.key.asString())
                    integerArgument("value", bounds.first, bounds.last, block = valueBlock)
                }
            }
        }
    }
}
