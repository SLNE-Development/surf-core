package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.util.INFINITE_DURATION
import dev.slne.surf.core.minestom.essentials.util.broadcastTranslated
import dev.slne.surf.core.minestom.essentials.util.countdownParts
import dev.slne.surf.core.minestom.essentials.util.failTranslated
import dev.slne.surf.core.minestom.essentials.util.senderName
import dev.slne.surf.core.minestom.essentials.util.shouldAnnounceRestart
import java.time.Duration
import kotlin.system.exitProcess
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandSender
import net.minestom.server.sound.SoundEvent
import net.minestom.server.timer.Task
import net.minestom.server.timer.TaskSchedule

/**
 * This duration in [language] with every non-zero part down to seconds ("1 Minute, 5 Sekunden"),
 * in the variable value colour; [INFINITE_DURATION] reads as unlimited.
 */
internal fun Duration.countdown(language: String): Component {
    val parts = countdownParts()
        ?: return SurfTranslations.translate(language, "essentials.duration.unlimited").color(Colors.VARIABLE_VALUE)
    return parts.joinToComponent { (key, value) ->
        SurfTranslations.translate(language, key, "count" to value).color(Colors.VARIABLE_VALUE)
    }
}

/** `/stop`: notifies the holders of the stop notification, kicks everybody and ends the process. */
fun stopCommand() = commandTree("stop") {
    withPermission(CorePermissions.Essentials.STOP_COMMAND)
    anyExecutor { sender, _ ->
        sender.sendTranslated("essentials.stop.stopping")
        broadcastTranslated(
            "essentials.stop.notify",
            "player" to sender.senderName,
            permission = CorePermissions.Essentials.STOP_NOTIFY,
        )

        shutdown("essentials.stop.kick")
    }
}

/**
 * Kicks every player with [kickKey] in their language and ends the process.
 *
 * Stopping Minestom alone is not enough: threads that are not daemons, such as the OkHttp
 * dispatchers of HTTP clients, keep the JVM running. Exiting runs the shutdown hook of the surf
 * api, which stops the server and flushes the logs. The exit runs on its own thread, because the
 * hook waits for the tick thread.
 */
private fun shutdown(kickKey: String) {
    MinecraftServer.getConnectionManager().onlinePlayers.forEach { it.kick(it.translate(kickKey)) }
    // Let the kicks go out before the server stops.
    MinecraftServer.getSchedulerManager().scheduleNextTick {
        Thread({ exitProcess(0) }, "surf-core-shutdown").start()
    }
}

/**
 * The restart countdown. The restart itself is the container's job, as on Paper: the server stops
 * and is started again from outside. While it shuts down, joins are refused.
 */
object RestartService {
    @Volatile
    private var countdown: Task? = null

    @Volatile
    var shuttingDown = false
        private set

    val isScheduled get() = countdown != null

    fun cancel(): Boolean {
        val task = countdown ?: return false
        task.cancel()
        countdown = null
        return true
    }

    fun schedule(delay: Duration, reason: String?) {
        cancel()
        val total = delay.seconds
        var remaining = total

        countdown = MinecraftServer.getSchedulerManager().buildTask {
            if (remaining <= 0) {
                cancel()
                broadcastTranslated("essentials.restart.now")
                restartNow()
                return@buildTask
            }

            val remainingDuration = Duration.ofSeconds(remaining)
            val players = MinecraftServer.getConnectionManager().onlinePlayers
            if (shouldAnnounceRestart(remaining, total)) {
                players.forEach {
                    val time = remainingDuration.countdown(it.language())
                    if (reason != null) {
                        it.sendTranslated(
                            "essentials.restart.countdown-reason",
                            "time" to time,
                            "reason" to reason.toSmallCaps(),
                        )
                    } else {
                        it.sendTranslated("essentials.restart.countdown", "time" to time)
                    }
                    it.playSound(Sound.sound(SoundEvent.BLOCK_NOTE_BLOCK_PLING, Sound.Source.MASTER, 1f, 1f), Sound.Emitter.self())
                }
            }
            players.forEach {
                it.sendActionBar(it.translate("essentials.restart.actionbar", "time" to remainingDuration.countdown(it.language())))
            }
            remaining--
        }.repeat(TaskSchedule.seconds(1)).schedule()
    }

    fun restartNow() {
        shuttingDown = true
        shutdown("essentials.restart.kick")
    }
}

private fun restartImmediately(sender: CommandSender) {
    sender.sendTranslated("essentials.restart.restarting")
    broadcastTranslated(
        "essentials.restart.notify",
        "player" to sender.senderName,
        permission = CorePermissions.Essentials.RESTART_NOTIFY,
    )

    RestartService.restartNow()
}

private fun cancelRestart(sender: CommandSender) {
    if (!RestartService.cancel()) sender.failTranslated("essentials.restart.none-scheduled")

    sender.sendTranslated("essentials.restart.cancelled")
    broadcastTranslated("essentials.restart.cancelled-broadcast")
}

private fun scheduleRestart(sender: CommandSender, args: CommandArguments) {
    val delay: Duration = args.get("delay")
    if (delay == INFINITE_DURATION || delay.seconds < 1) {
        sender.failTranslated("essentials.restart.delay-too-short")
    }
    RestartService.schedule(delay, args.getOptional<String>("reason"))
    sender.sendTranslated("essentials.restart.countdown", "time" to delay.countdown(sender.language()))
}

/** `/restart [#cancel | <delay> [reason]]`, the shortcut of `/surfcore essentials restart`. */
fun restartShortcut() = commandTree("restart") {
    withPermission(CorePermissions.Essentials.RESTART_COMMAND)
    anyExecutor { sender, _ -> restartImmediately(sender) }
    literalArgument("#cancel") {
        anyExecutor { sender, _ -> cancelRestart(sender) }
    }
    then(DurationArgument("delay").apply {
        anyExecutor(::scheduleRestart)
        then(RestartReasonArgument("reason").apply { anyExecutor(::scheduleRestart) })
    })
}

/**
 * The long form `/surfcore essentials restart [cancel | schedule <delay> [reason]]`; subcommand
 * labels cannot start with `#`, so the cancel action is called `cancel` here.
 */
internal fun CommandAPICommand.configureRestart() {
    anyExecutor { sender, _ -> restartImmediately(sender) }
    withSubcommand(subcommand("cancel") { anyExecutor { sender, _ -> cancelRestart(sender) } })
    withSubcommand(subcommand("schedule") {
        withArguments(DurationArgument("delay"), RestartReasonArgument("reason").setOptional(optional = true))
        anyExecutor(::scheduleRestart)
    })
}
