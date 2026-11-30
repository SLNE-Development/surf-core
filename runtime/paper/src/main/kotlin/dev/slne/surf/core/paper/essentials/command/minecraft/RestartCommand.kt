package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.adventure.sound
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.paper.essentials.command.argument.durationArgument
import dev.slne.surf.core.paper.essentials.command.argument.greedyRestartReasonArgument
import dev.slne.surf.core.paper.essentials.plugin
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import dev.slne.surf.core.paper.essentials.util.util.userContent
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.event.player.PlayerKickEvent

private var restartTask: ScheduledTask? = null
private var shutdownTask: ScheduledTask? = null
@Volatile
private var blockRestartJoins = false

private val pendingShutdownKicks: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

fun isRestartJoinBlocked() = blockRestartJoins

fun restartCommand() = commandTree("restart") {
    withPermission(EssentialsPermissionRegistry.RESTART_COMMAND)

    literalArgument("#cancel") {
        anyExecutor { executor, _ ->
            if (restartTask == null) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Es läuft kein geplanter Neustart.")
                }
            }

            restartTask?.cancel()
            restartTask = null
            shutdownTask?.cancel()
            shutdownTask = null
            blockRestartJoins = false
            pendingShutdownKicks.clear()

            executor.sendText {
                appendSuccessPrefix()
                success("Der geplante Neustart wurde abgebrochen.")
            }

            Bukkit.broadcast(buildText {
                appendErrorPrefix()
                error("Der geplante Neustart wurde abgebrochen.")
            })
        }
    }

    anyExecutor { executor, _ ->
        executor.sendText {
            appendSuccessPrefix()
            success("Du startest den Server neu...")
        }

        Bukkit.broadcast(buildText {
            appendSuccessPrefix()
            variableValue(executor.name)
            success(" startet den Server neu...")
        }, EssentialsPermissionRegistry.RESTART_NOTIFY)

        beginRestartShutdown()
    }

    durationArgument("delay") {
        anyExecutor { executor, args ->
            val delay: Duration by args
            val seconds = delay.seconds

            if (seconds < 1) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Die Verzögerung muss mindestens 1 Sekunde betragen.")
                }
                return@anyExecutor
            }
            var remaining = Duration.ofSeconds(seconds)

            restartTask?.cancel()
            restartTask = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, {
                if (remaining.seconds <= 0) {
                    restartTask?.cancel()
                    restartTask = null

                    Bukkit.broadcast(buildText {
                        appendSuccessPrefix()
                        success("Der Server wird ")
                        variableValue("jetzt")
                        success(" neu gestartet...")
                    })

                    beginRestartShutdown()
                    return@runAtFixedRate
                }

                if (shouldNotify(remaining, delay)) {
                    forEachPlayer {
                        it.sendText {
                            appendSuccessPrefix()
                            success("Der Server wird in ")
                            variableValue(remaining.userContent())
                            success(" neu gestartet...")
                        }

                        it.playSound(sound {
                            type(Sound.BLOCK_NOTE_BLOCK_PLING)
                        }, net.kyori.adventure.sound.Sound.Emitter.self())
                    }
                }

                forEachPlayer {
                    it.sendActionBar(buildText {
                        success("Neustart in ")
                        variableValue(remaining.userContent())
                    })
                }

                remaining = remaining.minusSeconds(1)
            }, 0L, 1L, TimeUnit.SECONDS)
        }

        greedyRestartReasonArgument("reason") {
            anyExecutor { executor, args ->
                val delay: Duration by args
                val reason: String by args
                val seconds = delay.seconds

                if (seconds < 1) {
                    executor.sendText {
                        appendErrorPrefix()
                        error("Die Verzögerung muss mindestens 1 Sekunde betragen.")
                    }
                    return@anyExecutor
                }

                var remaining = Duration.ofSeconds(seconds)
                restartTask?.cancel()
                restartTask = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, {
                    if (remaining.seconds <= 0) {
                        restartTask?.cancel()
                        restartTask = null

                        Bukkit.broadcast(buildText {
                            appendSuccessPrefix()
                            success("Der Server wird ")
                            variableValue("jetzt")
                            success(" neu gestartet...")
                        })

                        beginRestartShutdown()
                        return@runAtFixedRate
                    }

                    if (shouldNotify(remaining, delay)) {
                        forEachPlayer {
                            it.sendText {
                                appendSuccessPrefix()
                                success("Der Server wird in ")
                                variableValue(remaining.userContent())
                                success(" neu gestartet...")
                                appendNewInfoPrefixedLine {
                                    spacer("Grund: ")
                                    info(reason.toSmallCaps())
                                }
                            }

                            it.playSound(sound {
                                type(Sound.BLOCK_NOTE_BLOCK_PLING)
                            }, net.kyori.adventure.sound.Sound.Emitter.self())
                        }
                    }

                    forEachPlayer {
                        it.sendActionBar(buildText {
                            success("Neustart in ")
                            variableValue(remaining.userContent())
                        })
                    }

                    remaining = remaining.minusSeconds(1)
                }, 0L, 1L, TimeUnit.SECONDS)
            }
        }
    }
}

private fun beginRestartShutdown() {
    blockRestartJoins = true
    pendingShutdownKicks.clear()

    Bukkit.getGlobalRegionScheduler().run(plugin) {
        saveAndKickOnlinePlayers()
        saveServerState()

        shutdownTask?.cancel()
        shutdownTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, { task ->
            val onlinePlayers = Bukkit.getOnlinePlayers()
            if (onlinePlayers.isNotEmpty()) {
                saveAndKickOnlinePlayers()
                return@runAtFixedRate
            }

            saveServerState()
            shutdownTask = null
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

            player.kick(buildText {
                error("Der Server wird neugestartet...")
            }, PlayerKickEvent.Cause.RESTART_COMMAND)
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

    val thresholds = mutableSetOf<Long>()

    var current = totalSeconds
    while (current > 600) {
        current /= 2
        thresholds.add(current)
    }

    val finerSteps = listOf(300L, 180L, 120L, 60L, 30L, 15L, 10L, 5L, 3L, 2L, 1L)
    thresholds.addAll(finerSteps.filter { it < totalSeconds })

    return remainingSeconds in thresholds
}