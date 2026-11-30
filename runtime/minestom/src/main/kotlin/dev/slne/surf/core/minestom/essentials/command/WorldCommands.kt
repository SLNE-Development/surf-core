package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.floatArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.timeArgument
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.util.displayName
import dev.slne.surf.core.minestom.essentials.util.ticksUntilTimeOfDay
import dev.slne.surf.core.minestom.essentials.util.userContent
import java.time.Duration
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Entity
import net.minestom.server.instance.Instance
import net.minestom.server.instance.Weather
import net.minestom.server.timer.TaskSchedule

/** The instance a world command acts on: the sender's, or every instance for the console. */
private fun CommandSender.targetInstances(): List<Instance> =
    (this as? Entity)?.instance?.let(::listOf) ?: MinecraftServer.getInstanceManager().instances.toList()

/** The sender's own instance for queries; the console needs exactly one instance. */
private fun CommandSender.queryInstance(): Instance =
    targetInstances().singleOrNull() ?: failCommand("Bitte führe diesen Befehl in einer Welt aus.")

private fun Instance.clock() = defaultClock() ?: failCommand("Diese Welt hat keine Uhr.")

private fun CommandSender.sendTimeInfo(label: String, instance: Instance, value: String) = sendText {
    appendInfoPrefix()
    info("Die")
    appendSpace()
    variableValue(label)
    appendSpace()
    info("in der Welt")
    appendSpace()
    variableValue(instance.displayName)
    appendSpace()
    info("beträgt")
    appendSpace()
    variableValue(value)
}

/** `/time` per instance after the vanilla 26.3 tree (default clock only; timelines are not supported). */
fun timeCommand() = commandTree("time") {
    withPermission(CorePermissions.Essentials.TIME_COMMAND)

    literalArgument("query") {
        anyExecutor { sender, _ ->
            val instance = sender.queryInstance()
            sender.sendTimeInfo("Zeit", instance, "${instance.time / 24_000L} Tage!")
        }
        literalArgument("time") {
            anyExecutor { sender, _ ->
                val instance = sender.queryInstance()
                sender.sendTimeInfo("Zeit", instance, "${instance.time} Ticks!")
            }
        }
        literalArgument("daytime") {
            anyExecutor { sender, _ ->
                val instance = sender.queryInstance()
                sender.sendTimeInfo("Tageszeit", instance, "${Math.floorMod(instance.time, 24_000L)} Ticks!")
            }
        }
        literalArgument("gametime") {
            anyExecutor { sender, _ ->
                val instance = sender.queryInstance()
                sender.sendTimeInfo("Spielzeit", instance, "${instance.worldAge} Ticks!")
            }
        }
    }

    literalArgument("set") {
        timeArgument("time") {
            anyExecutor { sender, args ->
                val ticks = args.get<Duration>("time").toMillis() / MinecraftServer.TICK_MS
                sender.targetInstances().forEach { it.time = ticks }
                sender.sendText {
                    appendSuccessPrefix()
                    success("Die Zeit wurde auf")
                    appendSpace()
                    variableValue("$ticks Ticks")
                    appendSpace()
                    success("gesetzt.")
                }
            }
        }

        then(NamedTimeArgument("timemarker").apply {
            anyExecutor { sender, args ->
                val namedTime: NamedTime = args.get("timemarker")
                sender.targetInstances().forEach { instance ->
                    instance.time += ticksUntilTimeOfDay(instance.time, namedTime.ticks)
                }
                sender.sendText {
                    appendSuccessPrefix()
                    success("Die Zeit wurde auf")
                    appendSpace()
                    variableValue(namedTime.timeName)
                    appendSpace()
                    success("gesetzt.")
                }
            }
        })
    }

    literalArgument("add") {
        then(SignedTimeArgument("time").apply {
            anyExecutor { sender, args ->
                val ticks: Int = args.get("time")
                sender.targetInstances().forEach { it.time += ticks }
                sender.sendText {
                    appendSuccessPrefix()
                    success("Die Zeit wurde um")
                    appendSpace()
                    variableValue("$ticks Ticks")
                    appendSpace()
                    success("erweitert.")
                }
            }
        })
    }

    literalArgument("pause") {
        anyExecutor { sender, _ ->
            sender.targetInstances().forEach { it.clock().pause() }
            sender.sendText {
                appendSuccessPrefix()
                success("Die Zeit wurde angehalten.")
            }
        }
    }

    literalArgument("resume") {
        anyExecutor { sender, _ ->
            sender.targetInstances().forEach { it.clock().resume() }
            sender.sendText {
                appendSuccessPrefix()
                success("Die Zeit läuft wieder.")
            }
        }
    }

    literalArgument("rate") {
        floatArgument("rate", min = 0.00001f, max = 1000f) {
            anyExecutor { sender, args ->
                val rate: Float = args.get("rate")
                sender.targetInstances().forEach { it.clock().rate(rate) }
                sender.sendText {
                    appendSuccessPrefix()
                    success("Die Zeit läuft nun mit der Geschwindigkeit ")
                    variableValue(rate)
                    success(".")
                }
            }
        }
    }
}

private enum class WeatherType(val key: String, val displayName: String, val weather: Weather) {
    CLEAR("clear", "Klar", Weather.CLEAR),
    RAIN("rain", "Regen", Weather.RAIN),
    THUNDER("thunder", "Gewitter", Weather.THUNDER),
}

private fun Weather.type(): WeatherType = when {
    thunderLevel() > 0 -> WeatherType.THUNDER
    rainLevel() > 0 -> WeatherType.RAIN
    else -> WeatherType.CLEAR
}

/** Bumped on every `/weather` change, so an old timed change does not revert a newer one. */
private val weatherGeneration = java.util.concurrent.ConcurrentHashMap<java.util.UUID, Int>()

/**
 * `/weather clear|rain|thunder [<duration>]` per instance. Minestom has no weather cycle: without a
 * duration the weather stays, with one it turns clear again afterwards.
 */
fun weatherCommand() = commandTree("weather") {
    withPermission(CorePermissions.Essentials.WEATHER_COMMAND)

    literalArgument("query") {
        anyExecutor { sender, _ ->
            val instance = sender.queryInstance()
            sender.sendText {
                appendInfoPrefix()
                info("In der Welt ")
                variableValue(instance.displayName)
                info(" ist das Wetter aktuell ")
                variableValue(instance.weather.type().displayName)
                info(".")
            }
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
    if (duration != null && duration.isZero) failCommand("Die Dauer muss mindestens 1 Tick betragen.")
    val instances = sender.targetInstances()

    for (instance in instances) {
        instance.weather = type.weather
        val generation = weatherGeneration.merge(instance.uuid, 1, Int::plus)!!
        if (duration != null && type != WeatherType.CLEAR) {
            instance.scheduler().buildTask {
                if (weatherGeneration[instance.uuid] == generation) instance.weather = Weather.CLEAR
            }.delay(TaskSchedule.duration(duration)).schedule()
        }
    }

    sender.sendText {
        appendSuccessPrefix()
        if (instances.size == 1) {
            success("Das Wetter in der Welt ")
            variableValue(instances.first().displayName)
        } else {
            success("Das Wetter in allen Welten")
        }
        success(" wurde zu ")
        variableValue(type.displayName)
        if (duration != null) {
            success(" für ")
            variableValue(duration.userContent())
        }
        success(" geändert.")
    }
}
