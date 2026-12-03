package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.sound
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.essentials.command.argument.DurationArgument
import dev.slne.surf.core.paper.essentials.command.argument.GreedyRestartReasonArgument
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.config.restartConfig
import dev.slne.surf.core.paper.essentials.util.util.broadcastTranslated
import dev.slne.surf.core.paper.essentials.util.util.countdown
import dev.slne.surf.core.paper.plugin
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.event.player.PlayerKickEvent

/**
 * The phase of a `/restart`. Commands, the countdown, the shutdown loop and the join gate run on
 * different threads, so the phase is one [AtomicReference] and every change is a compare-and-set.
 */
internal sealed interface RestartPhase {
    data object Idle : RestartPhase

    /** The countdown runs; [remainingSeconds] counts down once per second on the global region. */
    class Countdown(val remainingSeconds: AtomicLong) : RestartPhase {
        @Volatile
        var task: ScheduledTask? = null
    }

    /** Players are kicked; the server shuts down once they are gone or after [MAX_SHUTDOWN_TICKS]. */
    class ShuttingDown : RestartPhase {
        val ticks = AtomicInteger()

        @Volatile
        var task: ScheduledTask? = null
    }
}

/** The shutdown no longer waits for players after this many ticks (a plugin may cancel kicks). */
internal const val MAX_SHUTDOWN_TICKS = 200

/** Players whose kick did not take effect are kicked again this often (in ticks). */
private const val KICK_RETRY_TICKS = 20

private val restartPhase = AtomicReference<RestartPhase>(RestartPhase.Idle)

private val pendingShutdownKicks: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

/**
 * Whether joins are refused in [phase]: while shutting down, and during the last
 * [joinBlockSeconds] of a countdown (not for the whole countdown, which may last hours).
 */
internal fun isJoinBlocked(phase: RestartPhase, joinBlockSeconds: Long): Boolean = when (phase) {
    RestartPhase.Idle -> false
    is RestartPhase.Countdown -> phase.remainingSeconds.get() <= joinBlockSeconds
    is RestartPhase.ShuttingDown -> true
}

/** Whether the shutdown loop stops waiting: nobody is left, or the players stayed for too long. */
internal fun shouldShutDown(playersOnline: Int, ticks: Int): Boolean =
    playersOnline == 0 || ticks >= MAX_SHUTDOWN_TICKS

/** Whether a `/restart` refuses joins now (the `restart` join gate). */
fun isRestartJoinBlocked() = isJoinBlocked(restartPhase.get(), restartConfig.joinBlockSeconds)

/**
 * `/surfcore essentials restart schedule [delay [reason]]`, `… restart cancel`. Below `/surfcore`
 * the schedule form needs its own literal: CommandAPI appends nested subcommand literals after the
 * parent's arguments, so optional arguments next to `cancel` would break `/surfcore`.
 */
fun restartAction() = PaperAdminAction(
    "restart",
    CorePermissions.Essentials.RESTART_COMMAND,
    "essentials.admin.help.restart",
    "schedule [delay [reason]] | cancel",
) {
    subcommand("schedule") { configureRestartSchedule() }
    configureRestartCancel()
}

/** The shortcut `/restart [delay [reason]]`, `/restart cancel`. */
fun restartCommand() = commandAPICommand("restart") {
    withPermission(CorePermissions.Essentials.RESTART_COMMAND)
    configureRestartCancel()
    configureRestartSchedule()
}

private fun CommandAPICommand.configureRestartCancel() {
    subcommand("cancel") {
        anyExecutor { executor, _ ->
            when (val phase = restartPhase.getAndSet(RestartPhase.Idle)) {
                RestartPhase.Idle -> executor.failTranslated("essentials.restart.none-scheduled")
                is RestartPhase.Countdown -> phase.task?.cancel()
                is RestartPhase.ShuttingDown -> phase.task?.cancel()
            }
            pendingShutdownKicks.clear()

            executor.sendTranslated("essentials.restart.cancelled")
            broadcastTranslated("essentials.restart.cancelled-broadcast")
        }
    }
}

private fun CommandAPICommand.configureRestartSchedule() {
    withOptionalArguments(DurationArgument("delay"), GreedyRestartReasonArgument("reason"))

    anyExecutor { executor, args ->
        val delay = args.getOptional("delay").orElse(null) as Duration?
        val reason = args.getOptional("reason").orElse(null) as String?

        if (restartPhase.get() is RestartPhase.ShuttingDown) {
            executor.failTranslated("essentials.restart.already-restarting")
        }

        if (delay == null) {
            executor.sendTranslated("essentials.restart.restarting")

            broadcastTranslated(
                "essentials.restart.notify",
                "player" to executor.name,
                permission = CorePermissions.Essentials.RESTART_NOTIFY,
            )

            beginRestartShutdown()
            return@anyExecutor
        }

        // `infinite` parses to a negative duration and is rejected here as well.
        if (delay.seconds < 1) {
            executor.failTranslated("essentials.restart.delay-too-short")
        }

        scheduleRestart(delay, reason)
    }
}

private fun scheduleRestart(delay: Duration, reason: String?) {
    val countdown = RestartPhase.Countdown(AtomicLong(delay.seconds))
    when (val previous = restartPhase.getAndSet(countdown)) {
        is RestartPhase.Countdown -> previous.task?.cancel()
        else -> Unit
    }

    // On the global region: the countdown reads the online players and sends to all of them.
    countdown.task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, { task ->
        if (restartPhase.get() !== countdown) {
            task.cancel()
            return@runAtFixedRate
        }

        val remaining = Duration.ofSeconds(countdown.remainingSeconds.get())
        if (remaining.seconds <= 0) {
            task.cancel()
            if (restartPhase.compareAndSet(countdown, RestartPhase.ShuttingDown())) {
                broadcastTranslated("essentials.restart.now")
                startShutdownLoop()
            }
            return@runAtFixedRate
        }

        if (shouldNotify(remaining, delay)) {
            forEachPlayer {
                val time = remaining.countdown(it.language())
                if (reason != null) {
                    it.sendTranslated(
                        "essentials.restart.countdown-reason",
                        "time" to time,
                        "reason" to reason.toSmallCaps(),
                    )
                } else {
                    it.sendTranslated("essentials.restart.countdown", "time" to time)
                }

                it.playSound(sound {
                    type(Sound.BLOCK_NOTE_BLOCK_PLING)
                }, net.kyori.adventure.sound.Sound.Emitter.self())
            }
        }

        forEachPlayer {
            it.sendActionBar(it.translate("essentials.restart.actionbar", "time" to remaining.countdown(it.language())))
        }

        countdown.remainingSeconds.decrementAndGet()
    }, 1L, 20L)
}

/** Starts the restart shutdown right away (`/restart` without a delay), replacing a countdown. */
private fun beginRestartShutdown() {
    when (val previous = restartPhase.getAndSet(RestartPhase.ShuttingDown())) {
        is RestartPhase.Countdown -> previous.task?.cancel()
        is RestartPhase.ShuttingDown -> previous.task?.cancel()
        RestartPhase.Idle -> Unit
    }
    startShutdownLoop()
}

/**
 * Saves once, then kicks every player each tick until nobody is left (or [MAX_SHUTDOWN_TICKS]
 * passed) and shuts the server down, which saves again itself.
 */
private fun startShutdownLoop() {
    val phase = restartPhase.get() as? RestartPhase.ShuttingDown ?: return
    pendingShutdownKicks.clear()

    Bukkit.getGlobalRegionScheduler().run(plugin) {
        if (restartPhase.get() !== phase) return@run
        saveServerState()

        phase.task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, { task ->
            if (restartPhase.get() !== phase) {
                task.cancel()
                return@runAtFixedRate
            }

            val ticks = phase.ticks.getAndIncrement()
            val online = Bukkit.getOnlinePlayers()
            if (!shouldShutDown(online.size, ticks)) {
                if (ticks % KICK_RETRY_TICKS == 0) pendingShutdownKicks.clear()
                saveAndKickOnlinePlayers()
                return@runAtFixedRate
            }

            if (online.isNotEmpty()) {
                plugin.logger.warning("Restarting with ${online.size} players still online: their kick did not take effect.")
            }
            task.cancel()
            Bukkit.shutdown()
        }, 1L, 1L)
    }
}

private fun saveAndKickOnlinePlayers() {
    Bukkit.getOnlinePlayers().forEach { player ->
        val uniqueId = player.uniqueId

        if (!pendingShutdownKicks.add(uniqueId)) {
            return@forEach
        }

        val scheduler = player.scheduler.run(plugin, {
            runCatching {
                player.saveData()
            }.onFailure { throwable ->
                plugin.logger.log(
                    Level.WARNING,
                    "Could not save player data of ${player.name} before restart shutdown.",
                    throwable
                )
            }

            player.kick(player.translate("essentials.restart.kick"), PlayerKickEvent.Cause.RESTART_COMMAND)
        }, { pendingShutdownKicks.remove(uniqueId) })

        if (scheduler == null) {
            pendingShutdownKicks.remove(uniqueId)
        }
    }
}

private fun saveServerState() {
    val saveAllSucceeded = runCatching {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "save-all")
    }.onFailure { throwable ->
        plugin.logger.log(Level.WARNING, "Could not execute save-all before restart shutdown.", throwable)
    }.getOrDefault(false)

    if (saveAllSucceeded) {
        return
    }

    runCatching {
        server.worlds.forEach(World::save)
    }.onFailure { throwable ->
        plugin.logger.log(Level.WARNING, "Could not save worlds before restart shutdown.", throwable)
    }
}

private fun shouldNotify(remaining: Duration, total: Duration): Boolean {
    if (remaining.isZero || remaining.isNegative) {
        return false
    }

    if (remaining.seconds == total.seconds) {
        return true
    }

    val remainingSeconds = remaining.seconds
    val totalSeconds = total.seconds

    val config = restartConfig
    val thresholds = mutableSetOf<Long>()

    var current = totalSeconds
    while (current > config.halvingAboveSeconds) {
        current /= 2
        thresholds.add(current)
    }

    thresholds.addAll(config.countdownSteps.filter { it < totalSeconds })

    return remainingSeconds in thresholds
}