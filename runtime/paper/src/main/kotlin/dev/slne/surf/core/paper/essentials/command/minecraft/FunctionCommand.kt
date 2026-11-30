package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.LocationType
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.FunctionWrapper
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity

fun functionCommand() = commandTree("function") {
    withPermission(CorePermissions.Essentials.FUNCTION_COMMAND)
    functionArgument("name") {
        anyExecutor { executor, args ->
            if (rejectOnFolia(executor)) return@anyExecutor

            val name: Array<FunctionWrapper> by args
            val commands = name.sumOf { it.run() }

            sendFunctionsRun(executor, args, name.size, commands)
        }

        // `function <name> <arguments>`: the macro compound, validated by the vanilla command.
        greedyStringArgument("arguments") {
            anyExecutor { executor, args ->
                dispatchMacroFunction(executor, args, args.getRaw("arguments") ?: "")
            }
        }

        literalArgument("with") {
            literalArgument("block") {
                locationArgument("source", LocationType.BLOCK_POSITION) {
                    macroWithExecutor { args ->
                        val source: Location by args
                        "block ${source.blockX} ${source.blockY} ${source.blockZ}"
                    }
                    greedyStringArgument("path") {
                        macroWithExecutor { args ->
                            val source: Location by args
                            "block ${source.blockX} ${source.blockY} ${source.blockZ} ${args.getRaw("path")}"
                        }
                    }
                }
            }
            literalArgument("entity") {
                entitySelectorArgumentOneEntity("source") {
                    macroWithExecutor { args ->
                        val source: Entity by args
                        "entity ${source.uniqueId}"
                    }
                    greedyStringArgument("path") {
                        macroWithExecutor { args ->
                            val source: Entity by args
                            "entity ${source.uniqueId} ${args.getRaw("path")}"
                        }
                    }
                }
            }
            literalArgument("storage") {
                namespacedKeyArgument("source") {
                    macroWithExecutor { args ->
                        val source: NamespacedKey by args
                        "storage ${source.asString()}"
                    }
                    greedyStringArgument("path") {
                        macroWithExecutor { args ->
                            val source: NamespacedKey by args
                            "storage ${source.asString()} ${args.getRaw("path")}"
                        }
                    }
                }
            }
        }

        // essentials addition: run the functions as another entity.
        literalArgument("as") {
            entitySelectorArgumentOneEntity("entity") {
                anyExecutor { executor, args ->
                    if (rejectOnFolia(executor)) return@anyExecutor

                    val name: Array<FunctionWrapper> by args
                    val entity: Entity by args
                    val commands = name.sumOf { it.runAs(entity) }

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Die Funktion ")
                        variableValue(args.getRaw("name") ?: "")
                        success(" wurde als ")
                        variableValue(entity.name)
                        success(" ausgeführt (")
                        variableValue(commands)
                        success(" Befehle).")
                    }
                }
            }
        }
    }
}

private fun Argument<*>.macroWithExecutor(withClause: (CommandArguments) -> String) {
    anyExecutor { executor, args ->
        dispatchMacroFunction(executor, args, "with ${withClause(args)}")
    }
}

private fun rejectOnFolia(executor: CommandSender): Boolean {
    if (!Bukkit.getServer().isFolia()) return false

    executor.sendText {
        appendErrorPrefix()
        error("Der Function-Befehl wird auf Folia-Servern nicht unterstützt.")
    }
    return true
}

private fun sendFunctionsRun(executor: CommandSender, args: CommandArguments, functions: Int, commands: Int) {
    executor.sendText {
        appendSuccessPrefix()
        if (functions == 1) {
            success("Die Funktion ")
            variableValue(args.getRaw("name") ?: "")
            success(" wurde ausgeführt (")
        } else {
            variableValue(functions)
            success(" Funktionen aus ")
            variableValue(args.getRaw("name") ?: "")
            success(" wurden ausgeführt (")
        }
        variableValue(commands)
        success(" Befehle).")
    }
}

/**
 * Runs `function <name> <macroArguments>` through the vanilla command as the console, at the
 * caller's position and as the caller's entity (see [buildFunctionDispatchCommand]).
 */
private fun dispatchMacroFunction(executor: CommandSender, args: CommandArguments, macroArguments: String) {
    if (rejectOnFolia(executor)) return

    val location = executor.vanillaSourceLocation()
    val source = location?.let {
        FunctionDispatchSource(
            dimension = it.world.key.asString(),
            x = it.x,
            y = it.y,
            z = it.z,
            yaw = it.yaw,
            pitch = it.pitch,
            entity = executor.vanillaSourceEntity()?.uniqueId,
        )
    }
    val function = args.getRaw("name") ?: ""
    val command = buildFunctionDispatchCommand(function, macroArguments, source)

    if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
        executor.sendText {
            appendErrorPrefix()
            error("Die Funktion ")
            variableValue(function)
            error(" konnte nicht mit Makro-Argumenten ausgeführt werden.")
        }
        return
    }

    executor.sendText {
        appendSuccessPrefix()
        success("Die Funktion ")
        variableValue(function)
        success(" wurde mit Makro-Argumenten ausgeführt. Fehler der Makros stehen in der Konsole.")
    }
}
