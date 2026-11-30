package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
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
            val world = executor.commandSourceWorld()
            executor.sendTranslated(
                "essentials.weather.query",
                "world" to world.name,
                "weather" to world.getWeatherType().displayName(executor.language()),
            )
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
                        executor.sendTranslated("essentials.weather.duration-too-short")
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

    val language = executor.language()
    val weatherName = weather.displayName(language)
    if (infinite) {
        executor.sendTranslated("essentials.weather.changed-infinite", "weather" to weatherName)
        return
    }

    val (unitKey, count) = weatherDurationUnit(ticks)
    executor.sendTranslated(
        "essentials.weather.changed",
        "weather" to weatherName,
        "ticks" to ticks.toString(),
        "readable" to SurfTranslations.translate(language, unitKey, "count" to count).color(Colors.VARIABLE_VALUE),
    )
}

/**
 * The largest whole unit of [ticks] for "12000 Ticks (10 Minuten)": the translation key of the
 * unit (with a `count` plural) and the count.
 */
internal fun weatherDurationUnit(ticks: Int): Pair<String, Int> {
    val seconds = ticks / 20
    return when {
        seconds >= 3600 && seconds % 3600 == 0 -> "common.time.hours" to seconds / 3600
        seconds >= 60 && seconds % 60 == 0 -> "common.time.minutes" to seconds / 60
        else -> "essentials.duration.seconds" to seconds
    }
}
