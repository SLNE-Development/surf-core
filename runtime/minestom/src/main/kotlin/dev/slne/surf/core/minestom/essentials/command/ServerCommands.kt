package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import net.minestom.server.command.CommandSender
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.util.INFINITE_DURATION
import dev.slne.surf.core.minestom.essentials.util.broadcast
import dev.slne.surf.core.minestom.essentials.util.senderName
import dev.slne.surf.core.minestom.essentials.util.shouldAnnounceRestart
import dev.slne.surf.core.minestom.essentials.util.userContent
import java.time.Duration
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.minestom.server.MinecraftServer
import net.minestom.server.sound.SoundEvent
import net.minestom.server.timer.Task
import net.minestom.server.timer.TaskSchedule

/** `/stop`: notifies the holders of the stop notification, kicks everybody and stops Minestom. */
fun stopCommand() = commandTree("stop") {
    withPermission(CorePermissions.Essentials.STOP_COMMAND)
    anyExecutor { sender, _ ->
        sender.sendText {
            appendSuccessPrefix()
            success("Der Server wird heruntergefahren...")
        }
        broadcast(buildText {
            appendSuccessPrefix()
            variableValue(sender.senderName)
            success(" fährt den Server herunter...")
        }, CorePermissions.Essentials.STOP_NOTIFY)

        shutdown(buildText { error("Der Server wird heruntergefahren...") })
    }
}

private fun shutdown(kickMessage: Component) {
    MinecraftServer.getConnectionManager().onlinePlayers.forEach { it.kick(kickMessage) }
    // Let the kicks go out before the server stops.
    MinecraftServer.getSchedulerManager().scheduleNextTick { MinecraftServer.stopCleanly() }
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
                broadcast(buildText {
                    appendSuccessPrefix()
                    success("Der Server wird ")
                    variableValue("jetzt")
                    success(" neu gestartet...")
                })
                restartNow()
                return@buildTask
            }

            val remainingText = Duration.ofSeconds(remaining).userContent()
            val players = MinecraftServer.getConnectionManager().onlinePlayers
            if (shouldAnnounceRestart(remaining, total)) {
                players.forEach {
                    it.sendText {
                        appendSuccessPrefix()
                        success("Der Server wird in ")
                        variableValue(remainingText)
                        success(" neu gestartet...")
                        if (reason != null) {
                            appendNewInfoPrefixedLine {
                                spacer("Grund: ")
                                info(reason.toSmallCaps())
                            }
                        }
                    }
                    it.playSound(Sound.sound(SoundEvent.BLOCK_NOTE_BLOCK_PLING, Sound.Source.MASTER, 1f, 1f), Sound.Emitter.self())
                }
            }
            players.forEach {
                it.sendActionBar(buildText {
                    success("Neustart in ")
                    variableValue(remainingText)
                })
            }
            remaining--
        }.repeat(TaskSchedule.seconds(1)).schedule()
    }

    fun restartNow() {
        shuttingDown = true
        shutdown(buildText { error("Der Server wird neugestartet...") })
    }
}

private fun restartImmediately(sender: CommandSender) {
    sender.sendText {
        appendSuccessPrefix()
        success("Du startest den Server neu...")
    }
    broadcast(buildText {
        appendSuccessPrefix()
        variableValue(sender.senderName)
        success(" startet den Server neu...")
    }, CorePermissions.Essentials.RESTART_NOTIFY)

    RestartService.restartNow()
}

private fun cancelRestart(sender: CommandSender) {
    if (!RestartService.cancel()) failCommand("Es läuft kein geplanter Neustart.")

    sender.sendText {
        appendSuccessPrefix()
        success("Der geplante Neustart wurde abgebrochen.")
    }
    broadcast(buildText {
        appendErrorPrefix()
        error("Der geplante Neustart wurde abgebrochen.")
    })
}

private fun scheduleRestart(sender: CommandSender, args: CommandArguments) {
    val delay: Duration = args.get("delay")
    if (delay == INFINITE_DURATION || delay.seconds < 1) {
        failCommand("Die Verzögerung muss mindestens 1 Sekunde betragen.")
    }
    RestartService.schedule(delay, args.getOptional<String>("reason"))
    sender.sendText {
        appendSuccessPrefix()
        success("Der Server wird in ")
        variableValue(delay.userContent())
        success(" neu gestartet.")
    }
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
