package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.floatArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.timeArgument
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.client.essentials.logic.countdown
import dev.slne.surf.core.minestom.essentials.util.displayName
import dev.slne.surf.core.minestom.essentials.util.failTranslated
import dev.slne.surf.core.core.client.essentials.logic.ticksUntilTimeOfDay
import java.time.Duration
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Entity
import net.minestom.server.instance.Instance
import net.minestom.server.instance.Weather
import net.minestom.server.tag.Tag
import net.minestom.server.timer.TaskSchedule

/** The instance a world command acts on: the sender's, or every instance for the console. */
private fun CommandSender.targetInstances(): List<Instance> =
    (this as? Entity)?.instance?.let(::listOf) ?: MinecraftServer.getInstanceManager().instances.toList()

/** The sender's own instance for queries; the console needs exactly one instance. */
private fun CommandSender.queryInstance(): Instance =
    targetInstances().singleOrNull() ?: failTranslated("essentials.common.no-world")

private fun Instance.clock(sender: CommandSender) =
    defaultClock() ?: sender.failTranslated("essentials.time.no-default-clock", "world" to displayName)

/** `/time` per instance after the vanilla 26.3 tree (default clock only; timelines are not supported). */
fun timeCommand() = commandTree("time") {
    withPermission(CorePermissions.Essentials.TIME_COMMAND)

    literalArgument("query") {
        anyExecutor { sender, _ ->
            val instance = sender.queryInstance()
            sender.sendTranslated("essentials.time.query-days", "world" to instance.displayName, "days" to instance.time / 24_000L)
        }
        literalArgument("time") {
            anyExecutor { sender, _ ->
                val instance = sender.queryInstance()
                sender.sendTranslated("essentials.time.query-time", "world" to instance.displayName, "ticks" to instance.time)
            }
        }
        literalArgument("daytime") {
            anyExecutor { sender, _ ->
                val instance = sender.queryInstance()
                sender.sendTranslated(
                    "essentials.time.query-daytime",
                    "world" to instance.displayName,
                    "ticks" to Math.floorMod(instance.time, 24_000L),
                )
            }
        }
        literalArgument("gametime") {
            anyExecutor { sender, _ ->
                val instance = sender.queryInstance()
                sender.sendTranslated("essentials.time.query-gametime", "world" to instance.displayName, "ticks" to instance.worldAge)
            }
        }
    }

    literalArgument("set") {
        timeArgument("time") {
            anyExecutor { sender, args ->
                val ticks = args.get<Duration>("time").toMillis() / MinecraftServer.TICK_MS
                sender.targetInstances().forEach { it.time = ticks }
                sender.sendTranslated("essentials.time.set", "ticks" to ticks)
            }
        }

        then(NamedTimeArgument("timemarker").apply {
            anyExecutor { sender, args ->
                val namedTime: NamedTime = args.get("timemarker")
                sender.targetInstances().forEach { instance ->
                    instance.time += ticksUntilTimeOfDay(instance.time, namedTime.ticks)
                }
                sender.sendTranslated(
                    "essentials.time.set-marker",
                    "marker" to SurfTranslations.translator.raw(namedTime.markerKey,sender.language()),
                )
            }
        })
    }

    literalArgument("add") {
        then(SignedTimeArgument("time").apply {
            anyExecutor { sender, args ->
                val ticks: Int = args.get("time")
                sender.targetInstances().forEach { it.time += ticks }
                if (ticks >= 0) {
                    sender.sendTranslated("essentials.time.added", "ticks" to ticks)
                } else {
                    sender.sendTranslated("essentials.time.rewound", "ticks" to -ticks.toLong())
                }
            }
        })
    }

    literalArgument("pause") {
        anyExecutor { sender, _ ->
            sender.targetInstances().forEach { it.clock(sender).pause() }
            sender.sendTranslated("essentials.time.time-paused")
        }
    }

    literalArgument("resume") {
        anyExecutor { sender, _ ->
            sender.targetInstances().forEach { it.clock(sender).resume() }
            sender.sendTranslated("essentials.time.time-resumed")
        }
    }

    literalArgument("rate") {
        floatArgument("rate", min = 0.00001f, max = 1000f) {
            anyExecutor { sender, args ->
                val rate: Float = args.get("rate")
                sender.targetInstances().forEach { it.clock(sender).rate(rate) }
                sender.sendTranslated("essentials.time.time-rate", "rate" to rate.toString())
            }
        }
    }
}

private enum class WeatherType(val key: String, val weather: Weather) {
    CLEAR("clear", Weather.CLEAR),
    RAIN("rain", Weather.RAIN),
    THUNDER("thunder", Weather.THUNDER);

    /** The display name in [language] as plain text, so it takes the colour around it. */
    fun displayName(language: String): String = SurfTranslations.translator.raw("essentials.weather.type.$key", language)
}

private fun Weather.type(): WeatherType = when {
    thunderLevel() > 0 -> WeatherType.THUNDER
    rainLevel() > 0 -> WeatherType.RAIN
    else -> WeatherType.CLEAR
}

/**
 * Bumped on every `/weather` change, so an old timed change does not revert a newer one. Kept on the
 * instance itself (transient, never saved), so it goes away with the instance.
 */
private val WEATHER_GENERATION = Tag.Transient<Int>("surf_core_weather_generation").defaultValue(0)

/**
 * `/weather clear|rain|thunder [<duration>]` per instance. Minestom has no weather cycle: without a
 * duration the weather stays, with one it turns clear again afterwards.
 */
fun weatherCommand() = commandTree("weather") {
    withPermission(CorePermissions.Essentials.WEATHER_COMMAND)

    literalArgument("query") {
        anyExecutor { sender, _ ->
            val instance = sender.queryInstance()
            sender.sendTranslated(
                "essentials.weather.query",
                "world" to instance.displayName,
                "weather" to instance.weather.type().displayName(sender.language()),
            )
        }
    }

    for (type in WeatherType.entries) {
        literalArgument(type.key) {
            anyExecutor { sender, _ -> setWeather(sender, type, null) }
            timeArgument("duration") {
                anyExecutor { sender, args -> setWeather(sender, type, args.get<Duration>("duration")) }
            }
        }
    }
}

private fun setWeather(sender: CommandSender, type: WeatherType, duration: Duration?) {
    if (duration != null && duration.isZero) sender.failTranslated("essentials.weather.duration-too-short")
    val instances = sender.targetInstances()

    for (instance in instances) {
        instance.weather = type.weather
        val generation = instance.updateAndGetTag(WEATHER_GENERATION) { it + 1 }
        if (duration != null && type != WeatherType.CLEAR) {
            instance.scheduler().buildTask {
                if (instance.getTag(WEATHER_GENERATION) == generation) instance.weather = Weather.CLEAR
            }.delay(TaskSchedule.duration(duration)).schedule()
        }
    }

    val language = sender.language()
    val weather = "weather" to type.displayName(language)
    val single = instances.singleOrNull()
    when {
        single != null && duration != null -> sender.sendTranslated(
            "essentials.weather.changed-world-duration",
            "world" to single.displayName,
            weather,
            "duration" to duration.countdown(language),
        )

        single != null -> sender.sendTranslated("essentials.weather.changed-world", "world" to single.displayName, weather)
        duration != null -> sender.sendTranslated(
            "essentials.weather.changed-all-duration",
            weather,
            "duration" to duration.countdown(language),
        )

        else -> sender.sendTranslated("essentials.weather.changed-all", weather)
    }
}
