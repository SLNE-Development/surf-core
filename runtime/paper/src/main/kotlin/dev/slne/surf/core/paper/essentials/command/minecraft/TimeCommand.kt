package dev.slne.surf.core.paper.essentials.command.minecraft

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.LiteralArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import dev.slne.surf.api.paper.SurfApiPaper
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.SignedTimeArgument
import dev.slne.surf.core.paper.essentials.command.argument.TimelineArgument
import dev.slne.surf.core.paper.essentials.command.argument.WorldClockArgument
import dev.slne.surf.core.paper.essentials.command.argument.namedTimeArgument
import dev.slne.surf.core.paper.essentials.command.failTranslated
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
    return clock ?: sender.failTranslated("essentials.time.no-default-clock", "world" to sender.world.name)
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

    sender.sendTranslated("essentials.time.set", "ticks" to ticks)
}

private fun setTimeMarker(sender: NativeProxyCommandSender, clock: WorldClock, namedTime: NamedTime) {
    if (namedTime.clockKey != clock.keyName) {
        sender.failTranslated("essentials.time.no-marker", "clock" to clock.keyName, "marker" to namedTime.key)
    }

    forEveryWorld { world ->
        world.setFullTime(clock, namedTime.resolveTarget(world.getFullTime(clock)))
    }

    sender.sendTranslated(
        "essentials.time.set-marker",
        "marker" to SurfTranslations.translator.raw(namedTime.nameKey, sender.language()),
    )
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

    if (ticks >= 0) {
        sender.sendTranslated("essentials.time.added", "ticks" to ticks)
    } else {
        sender.sendTranslated("essentials.time.rewound", "ticks" to -ticks.toLong())
    }
}

private fun setPaused(sender: NativeProxyCommandSender, clock: WorldClock, paused: Boolean) {
    if (sender.world.isClockPaused(clock) == paused) {
        sender.failTranslated(
            if (paused) "essentials.time.already-paused" else "essentials.time.already-running",
            "clock" to clock.keyName,
        )
    }

    forEveryWorld { it.setClockPaused(clock, paused) }

    sender.sendTranslated(if (paused) "essentials.time.paused" else "essentials.time.resumed", "clock" to clock.keyName)
}

private fun setRate(sender: NativeProxyCommandSender, clock: WorldClock, rate: Float) {
    if (sender.world.getClockRate(clock) == rate) {
        sender.failTranslated("essentials.time.rate-unchanged", "clock" to clock.keyName, "rate" to rate.toString())
    }

    forEveryWorld { it.setClockRate(clock, rate) }

    sender.sendTranslated("essentials.time.rate", "clock" to clock.keyName, "rate" to rate.toString())
}

private fun queryTime(sender: NativeProxyCommandSender, clock: WorldClock) {
    val world = sender.world
    plugin.launch(plugin.globalRegionDispatcher) {
        val time = world.getFullTime(clock)

        sender.sendTranslated("essentials.time.query", "clock" to clock.keyName, "world" to world.name, "ticks" to time)
    }
}

private fun queryGameTime(sender: NativeProxyCommandSender) {
    val world = sender.world
    plugin.launch(plugin.globalRegionDispatcher) {
        val time = world.gameTime

        sender.sendTranslated("essentials.time.query-gametime", "world" to world.name, "ticks" to time)
    }
}

private fun queryTimeline(
    sender: NativeProxyCommandSender,
    clock: WorldClock,
    timeline: Timeline,
    repetitions: Boolean,
) {
    if (!clock.sameAs(timeline.clock())) {
        sender.failTranslated(
            "essentials.time.timeline-wrong-clock",
            "timeline" to timeline.key().asString(),
            "clock" to clock.keyName,
        )
    }

    val world = sender.world
    val period = timeline.periodTicks().let { if (it.isPresent) it.asInt else null }
    plugin.launch(plugin.globalRegionDispatcher) {
        val total = world.getFullTime(clock)
        val timelinePlaceholder = "timeline" to timeline.key().asString()

        if (repetitions) {
            sender.sendTranslated(
                "essentials.time.query-timeline-repetitions",
                timelinePlaceholder,
                "world" to world.name,
                "count" to timelineRepetitions(total, period),
            )
        } else {
            sender.sendTranslated(
                "essentials.time.query-timeline",
                timelinePlaceholder,
                "world" to world.name,
                "ticks" to timelineCurrentTicks(total, period),
            )
        }
    }
}
