package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.entity.Player

private const val DEFAULT_SPEED_FLY = 0.1f
private const val DEFAULT_SPEED_WALK = 0.2f

fun speedCommand() = commandTree("speed") {
    withPermission(EssentialsPermissionRegistry.SPEED_COMMAND)
    playerExecutor { player, _ ->
        player.walkSpeed = DEFAULT_SPEED_WALK
        player.flySpeed = DEFAULT_SPEED_FLY

        player.sendText {
            appendSuccessPrefix()
            success("Deine Geh- und Fluggeschwindigkeit wurde zurückgesetzt.")
        }
    }

    doubleArgument("speed") {
        playerExecutor { player, arguments ->
            val speed: Double by arguments

            if (speed !in 0.0..10.0) {
                player.sendText {
                    appendErrorPrefix()
                    error("Die Geschwindigkeit muss zwischen 0 und 10 liegen.")
                }
                return@playerExecutor
            }

            player.walkSpeed = (speed.toFloat() / 10).coerceIn(0.0f, 1.0f)
            player.flySpeed = (speed.toFloat() / 10).coerceIn(0.0f, 1.0f)

            player.sendText {
                appendSuccessPrefix()
                success("Deine Geh- und Fluggeschwindigkeit wurde auf ")
                variableValue(speed.toString())
                success(" gesetzt.")
            }
        }
    }

    literalArgument("walk") {
        withPermission(EssentialsPermissionRegistry.SPEED_COMMAND_WALK)
        playerExecutor { player, _ ->
            player.walkSpeed = DEFAULT_SPEED_WALK

            player.sendText {
                appendSuccessPrefix()
                success("Deine Gehgeschwindigkeit wurde zurückgesetzt.")
            }
        }
        doubleArgument("speed") {
            playerExecutor { player, arguments ->
                val speed: Double by arguments

                if (speed !in 0.0..10.0) {
                    player.sendText {
                        appendErrorPrefix()
                        error("Die Geschwindigkeit muss zwischen 0 und 10 liegen.")
                    }
                    return@playerExecutor
                }

                player.walkSpeed = (speed.toFloat() / 10).coerceIn(0.0f, 1.0f)

                player.sendText {
                    appendSuccessPrefix()
                    success("Deine Gehgeschwindigkeit wurde auf ")
                    variableValue(speed.toString())
                    success(" gesetzt.")
                }
            }

            entitySelectorArgumentOnePlayer("player") {
                withPermission(EssentialsPermissionRegistry.SPEED_COMMAND_WALK_OTHERS)
                anyExecutor { executor, args ->
                    val player: Player by args
                    val speed: Double by args

                    if (speed !in 0.0..10.0) {
                        executor.sendText {
                            appendErrorPrefix()
                            error("Die Geschwindigkeit muss zwischen 0 und 10 liegen.")
                        }
                        return@anyExecutor
                    }

                    player.walkSpeed = (speed.toFloat() / 10).coerceIn(0.0f, 1.0f)

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Du hast die Gehgeschwindigkeit von ")
                        variableValue(player.name)
                        success(" auf ")
                        variableValue(speed.toString())
                        success(" gesetzt.")
                    }
                }
            }
        }
    }

    literalArgument("fly") {
        withPermission(EssentialsPermissionRegistry.SPEED_COMMAND_FLY)
        playerExecutor { player, _ ->
            player.flySpeed = DEFAULT_SPEED_FLY

            player.sendText {
                appendSuccessPrefix()
                success("Deine Fluggeschwindigkeit wurde zurückgesetzt.")
            }
        }
        doubleArgument("speed") {
            playerExecutor { player, arguments ->
                val speed: Double by arguments

                if (speed !in 0.0..10.0) {
                    player.sendText {
                        appendErrorPrefix()
                        error("Die Geschwindigkeit muss zwischen 0 und 10 liegen.")
                    }
                    return@playerExecutor
                }

                player.flySpeed = (speed.toFloat() / 10).coerceIn(0.0f, 1.0f)

                player.sendText {
                    appendSuccessPrefix()
                    success("Deine Fluggeschwindigkeit wurde auf ")
                    variableValue(speed.toString())
                    success(" gesetzt.")
                }
            }

            entitySelectorArgumentOnePlayer("player") {
                withPermission(EssentialsPermissionRegistry.SPEED_COMMAND_FLY_OTHERS)
                anyExecutor { executor, args ->
                    val player: Player by args
                    val speed: Double by args

                    if (speed !in 0.0..10.0) {
                        executor.sendText {
                            appendErrorPrefix()
                            error("Die Geschwindigkeit muss zwischen 0 und 10 liegen.")
                        }
                        return@anyExecutor
                    }

                    player.flySpeed = (speed.toFloat() / 10).coerceIn(0.0f, 1.0f)

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Du hast die Fluggeschwindigkeit von ")
                        variableValue(player.name)
                        success(" auf ")
                        variableValue(speed.toString())
                        success(" gesetzt.")
                    }
                }
            }
        }
    }
}