package dev.slne.surf.core.paper.essentials.command.minecraft

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.LiteralArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.SurfApiPaper
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.essentials.command.argument.SignedTimeArgument
import dev.slne.surf.core.paper.essentials.command.argument.TimelineArgument
import dev.slne.surf.core.paper.essentials.command.argument.WorldClockArgument
import dev.slne.surf.core.paper.essentials.command.argument.namedTimeArgument
import dev.slne.surf.core.paper.essentials.util.time.NamedTime
import dev.slne.surf.core.paper.essentials.util.time.addClockTicks
import dev.slne.surf.core.paper.essentials.util.time.timelineCurrentTicks
import dev.slne.surf.core.paper.essentials.util.time.timelineRepetitions
import dev.slne.surf.core.paper.plugin
import io.papermc.paper.world.Timeline
import io.papermc.paper.world.WorldClock
import org.bukkit.Bukkit
import org.bukkit.World

/** Gets the clock a `/time` node works on: the world's default clock, or `of <clock>`. */
private typealias TimeClockGetter = (NativeProxyCommandSender, CommandArguments) -> WorldClock

/** `time add` skips smoothly for positive amounts within this range on a world's default clock. */
private val SMOOTH_SKIP_RANGE = 100..24_000

/**
 * `/time` after the vanilla 26.3 tree: `set|add|pause|resume|rate|query` on the source world's
 * default clock, and the same on any clock with `of <clock>`. Changes apply to every world (like
 * vanilla's server-wide clocks), queries read the source's world.
 */
fun timeCommand() = commandTree("time") {
    withPermission(CorePermissions.Essentials.TIME_COMMAND)
    clockNodes({ sender, _ -> defaultClockOf(sender) }, withGameTime = true).forEach { then(it) }

    literalArgument("of") {
        argument(WorldClockArgument("clock")) {
            clockNodes({ _, args -> args["clock"] as WorldClock }, withGameTime = false).forEach { then(it) }
        }
    }
}

private fun clockNodes(clockOf: TimeClockGetter, withGameTime: Boolean): List<Argument<*>> = listOf(
    LiteralArgument("set").apply {
        timeArgument("time") {
            nativeExecutor { sender, args ->
                setTime(sender, clockOf(sender, args), (args["time"] as Int).toLong())
            }
        }
        namedTimeArgument("timemarker") {
            nativeExecutor { sender, args ->
                setTimeMarker(sender, clockOf(sender, args), args["timemarker"] as NamedTime)
            }
        }
    },
    LiteralArgument("add").apply {
        argument(SignedTimeArgument("time")) {
            nativeExecutor { sender, args ->
                addTime(sender, clockOf(sender, args), args["time"] as Int)
            }
        }
    },
    LiteralArgument("pause").apply {
        nativeExecutor { sender, args -> setPaused(sender, clockOf(sender, args), true) }
    },
    LiteralArgument("resume").apply {
        nativeExecutor { sender, args -> setPaused(sender, clockOf(sender, args), false) }
    },
    LiteralArgument("rate").apply {
        floatArgument("rate", 1.0E-5f, 1000.0f) {
            nativeExecutor { sender, args -> setRate(sender, clockOf(sender, args), args["rate"] as Float) }
        }
    },
    LiteralArgument("query").apply {
        literalArgument("time") {
            nativeExecutor { sender, args -> queryTime(sender, clockOf(sender, args)) }
        }
        if (withGameTime) {
            literalArgument("gametime") {
                nativeExecutor { sender, _ -> queryGameTime(sender) }
            }
        }
        argument(TimelineArgument("timeline")) {
            nativeExecutor { sender, args ->
                queryTimeline(sender, clockOf(sender, args), args["timeline"] as Timeline, repetitions = false)
            }
            literalArgument("repetition") {
                nativeExecutor { sender, args ->
                    queryTimeline(sender, clockOf(sender, args), args["timeline"] as Timeline, repetitions = true)
                }
            }
        }
    },
)

private fun defaultClockOf(sender: NativeProxyCommandSender): WorldClock {
    val clock: WorldClock? = sender.world.defaultClock
    return clock ?: failCommand("Die Welt ${sender.world.name} hat keine Standard-Uhr.")
}

private val WorldClock.keyName get() = key().asString()

private fun WorldClock.sameAs(other: WorldClock?) = other != null && key() == other.key()

/** Runs [block] for every world on the global region. */
private fun forEveryWorld(block: suspend (World) -> Unit) {
    plugin.launch(plugin.globalRegionDispatcher) {
        Bukkit.getWorlds().forEach { block(it) }
    }
}

private fun setTime(sender: NativeProxyCommandSender, clock: WorldClock, ticks: Long) {
    forEveryWorld { it.setFullTime(clock, ticks) }

    sender.sendText {
        appendSuccessPrefix()
        success("Die Zeit wurde auf")
        appendSpace()
        variableValue("$ticks Ticks")
        appendSpace()
        success("gesetzt.")
    }
}

private fun setTimeMarker(sender: NativeProxyCommandSender, clock: WorldClock, namedTime: NamedTime) {
    if (namedTime.clockKey != clock.keyName) {
        failCommand("Die Uhr ${clock.keyName} hat keine Zeitmarke ${namedTime.key}.")
    }

    forEveryWorld { world ->
        world.setFullTime(clock, namedTime.resolveTarget(world.getFullTime(clock)))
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

private fun addTime(sender: NativeProxyCommandSender, clock: WorldClock, ticks: Int) {
    forEveryWorld { world ->
        val defaultClock: WorldClock? = world.defaultClock
        if (ticks in SMOOTH_SKIP_RANGE && clock.sameAs(defaultClock)) {
            SurfApiPaper.skipTimeSmoothly(world, ticks.toLong())
        } else {
            world.setFullTime(clock, addClockTicks(world.getFullTime(clock), ticks.toLong()))
        }
    }

    sender.sendText {
        appendSuccessPrefix()
        if (ticks >= 0) {
            success("Die Zeit wurde um")
            appendSpace()
            variableValue("$ticks Ticks")
            appendSpace()
            success("erweitert.")
        } else {
            success("Die Zeit wurde um")
            appendSpace()
            variableValue("${-ticks.toLong()} Ticks")
            appendSpace()
            success("zurückgedreht.")
        }
    }
}

private fun setPaused(sender: NativeProxyCommandSender, clock: WorldClock, paused: Boolean) {
    if (sender.world.isClockPaused(clock) == paused) {
        failCommand(
            if (paused) "Die Uhr ${clock.keyName} ist bereits angehalten."
            else "Die Uhr ${clock.keyName} läuft bereits."
        )
    }

    forEveryWorld { it.setClockPaused(clock, paused) }

    sender.sendText {
        appendSuccessPrefix()
        success("Die Uhr")
        appendSpace()
        variableValue(clock.keyName)
        appendSpace()
        success(if (paused) "wurde angehalten." else "läuft wieder.")
    }
}

private fun setRate(sender: NativeProxyCommandSender, clock: WorldClock, rate: Float) {
    if (sender.world.getClockRate(clock) == rate) {
        failCommand("Die Uhr ${clock.keyName} läuft bereits mit der Rate $rate.")
    }

    forEveryWorld { it.setClockRate(clock, rate) }

    sender.sendText {
        appendSuccessPrefix()
        success("Die Rate der Uhr")
        appendSpace()
        variableValue(clock.keyName)
        appendSpace()
        success("wurde auf")
        appendSpace()
        variableValue(rate.toString())
        appendSpace()
        success("gesetzt.")
    }
}

private fun queryTime(sender: NativeProxyCommandSender, clock: WorldClock) {
    val world = sender.world
    plugin.launch(plugin.globalRegionDispatcher) {
        val time = world.getFullTime(clock)

        sender.sendText {
            appendInfoPrefix()
            info("Die")
            appendSpace()
            variableValue("Zeit")
            appendSpace()
            info("der Uhr")
            appendSpace()
            variableValue(clock.keyName)
            appendSpace()
            info("in der Welt")
            appendSpace()
            variableValue(world.name)
            appendSpace()
            info("beträgt")
            appendSpace()
            variableValue("$time Ticks!")
        }
    }
}

private fun queryGameTime(sender: NativeProxyCommandSender) {
    val world = sender.world
    plugin.launch(plugin.globalRegionDispatcher) {
        val time = world.gameTime

        sender.sendText {
            appendInfoPrefix()
            info("Die")
            appendSpace()
            variableValue("Spielzeit")
            appendSpace()
            info("in der Welt")
            appendSpace()
            variableValue(world.name)
            appendSpace()
            info("beträgt")
            appendSpace()
            variableValue("$time Ticks!")
        }
    }
}

private fun queryTimeline(
    sender: NativeProxyCommandSender,
    clock: WorldClock,
    timeline: Timeline,
    repetitions: Boolean,
) {
    if (!clock.sameAs(timeline.clock())) {
        failCommand("Die Zeitleiste ${timeline.key().asString()} gehört nicht zur Uhr ${clock.keyName}.")
    }

    val world = sender.world
    val period = timeline.periodTicks().let { if (it.isPresent) it.asInt else null }
    plugin.launch(plugin.globalRegionDispatcher) {
        val total = world.getFullTime(clock)

        sender.sendText {
            appendInfoPrefix()
            info("Die Zeitleiste")
            appendSpace()
            variableValue(timeline.key().asString())
            appendSpace()
            info("in der Welt")
            appendSpace()
            variableValue(world.name)
            appendSpace()
            if (repetitions) {
                info("hat sich")
                appendSpace()
                variableValue("${timelineRepetitions(total, period)} Mal")
                appendSpace()
                info("wiederholt!")
            } else {
                info("steht bei")
                appendSpace()
                variableValue("${timelineCurrentTicks(total, period)} Ticks!")
            }
        }
    }
}
