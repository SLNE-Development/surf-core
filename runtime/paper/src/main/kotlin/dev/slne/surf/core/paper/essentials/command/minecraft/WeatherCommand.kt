package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.command.argument.durationArgument
import dev.slne.surf.core.paper.essentials.command.argument.weatherTypeArgument
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import dev.slne.surf.core.paper.essentials.util.util.ticks
import dev.slne.surf.core.paper.essentials.util.util.userContent
import dev.slne.surf.core.paper.essentials.util.weather.WeatherType
import dev.slne.surf.core.paper.essentials.util.weather.getWeatherType
import java.time.Duration
import org.bukkit.Bukkit

fun weatherCommand() = commandTree("weather") {
    withPermission(EssentialsPermissionRegistry.WEATHER_COMMAND)

    literalArgument("query") {
        playerExecutor { player, _ ->
            player.sendText {
                appendInfoPrefix()
                info("In der Welt ")
                variableValue(player.world.name)
                info(" ist das Wetter aktuell ")
                variableValue(player.world.getWeatherType().displayName)
                info(".")
            }
        }
    }

    weatherTypeArgument("weather") {
        anyExecutor { sender, arguments ->
            val weather: WeatherType by arguments

            Bukkit.getWorlds().forEach {
                weather.setWeather(it, 6000)
            }

            sender.sendText {
                appendSuccessPrefix()
                success("Das Wetter in allen Welten wurde zu ")
                variableValue(weather.displayName)
                success(" geändert.")
            }
        }

        durationArgument("duration") {
            anyExecutor { sender, arguments ->
                val weather: WeatherType by arguments
                val duration: Duration by arguments

                Bukkit.getWorlds().forEach {
                    weather.setWeather(it, duration.toMillis().ticks())
                }

                sender.sendText {
                    appendSuccessPrefix()
                    success("Das Wetter in allen Welten wurde zu ")
                    variableValue(weather.displayName)
                    success(" für ")
                    variableValue(duration.userContent())
                    success(" geändert.")
                }
            }
        }
    }
}