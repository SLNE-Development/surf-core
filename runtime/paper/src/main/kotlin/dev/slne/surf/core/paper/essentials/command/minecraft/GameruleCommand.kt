package dev.slne.surf.core.paper.essentials.command.minecraft

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.util.GameRuleWrapper
import dev.slne.surf.core.paper.plugin
import net.kyori.adventure.text.Component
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
                    val world = executor.commandSourceWorld()
                    val value = world.getGameRuleValue(rule)

                    executor.sendTranslated(
                        "essentials.gamerule.query",
                        "rule" to ruleComponent(rule),
                        "value" to value.toString(),
                        "world" to world.name,
                    )
                }

                val valueBlock: Argument<*>.() -> Unit = {
                    anyExecutor { executor, args ->
                        val value = args["value"] as Any

                        plugin.launch(plugin.globalRegionDispatcher) {
                            executor.server.worlds.forEach { it.setGameRule(rule, value) }

                            executor.sendTranslated(
                                "essentials.gamerule.set-all",
                                "rule" to ruleComponent(rule),
                                "value" to value.toString(),
                            )
                        }
                    }

                    worldArgument("world") {
                        anyExecutor { executor, args ->
                            val value = args["value"] as Any
                            val world: World by args

                            plugin.launch(plugin.globalRegionDispatcher) {
                                world.setGameRule(rule, value)

                                executor.sendTranslated(
                                    "essentials.gamerule.set-world",
                                    "rule" to ruleComponent(rule),
                                    "value" to value.toString(),
                                    "world" to world.name,
                                )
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

private fun ruleComponent(rule: GameRule<*>): Component =
    Component.translatable(rule.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
