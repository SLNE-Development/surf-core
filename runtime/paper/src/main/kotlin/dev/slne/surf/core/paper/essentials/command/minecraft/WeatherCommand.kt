package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.util.weather.WeatherType
import dev.slne.surf.core.paper.essentials.util.weather.getWeatherType
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

/**
 * `weather clear|rain|thunder [<duration>]` like vanilla (`minecraft:time`, ticks; vanilla's random
 * default duration when omitted). Essentials keeps `query`, adds `infinite` and changes the weather
 * in every world.
 */
fun weatherCommand() = commandTree("weather") {
    withPermission(CorePermissions.Essentials.WEATHER_COMMAND)

    literalArgument("query") {
        anyExecutor { executor, _ ->
            val world = executor.vanillaSourceWorld()
            executor.sendText {
                appendInfoPrefix()
                info("In der Welt ")
                variableValue(world.name)
                info(" ist das Wetter aktuell ")
                variableValue(world.getWeatherType().displayName)
                info(".")
            }
        }
    }

    for (weather in WeatherType.entries) {
        literalArgument(weather.literal) {
            anyExecutor { executor, _ ->
                changeWeather(executor, weather, weather.sampleDefaultDuration(), infinite = false)
            }

            timeArgument("duration") {
                anyExecutor { executor, args ->
                    val duration: Int by args
                    if (duration < 1) {
                        executor.sendText {
                            appendErrorPrefix()
                            error("Die Dauer muss mindestens 1 Tick betragen.")
                        }
                        return@anyExecutor
                    }
                    changeWeather(executor, weather, duration, infinite = false)
                }
            }

            literalArgument("infinite") {
                anyExecutor { executor, _ ->
                    changeWeather(executor, weather, Int.MAX_VALUE, infinite = true)
                }
            }
        }
    }
}

private fun changeWeather(executor: CommandSender, weather: WeatherType, ticks: Int, infinite: Boolean) {
    Bukkit.getWorlds().forEach { weather.setWeather(it, ticks) }

    executor.sendText {
        appendSuccessPrefix()
        success("Das Wetter in allen Welten wurde zu ")
        variableValue(weather.displayName)
        success(" für ")
        variableValue(if (infinite) "unbegrenzt" else formatWeatherTicks(ticks))
        success(" geändert.")
    }
}

/** `12000` → `12000 Ticks (10 Minuten)`. */
internal fun formatWeatherTicks(ticks: Int): String {
    val seconds = ticks / 20
    val readable = when {
        seconds >= 3600 && seconds % 3600 == 0 -> plural(seconds / 3600, "Stunde", "Stunden")
        seconds >= 60 && seconds % 60 == 0 -> plural(seconds / 60, "Minute", "Minuten")
        else -> plural(seconds, "Sekunde", "Sekunden")
    }
    return "$ticks Ticks ($readable)"
}

private fun plural(count: Int, one: String, other: String) = "$count ${if (count == 1) one else other}"
