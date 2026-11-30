package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.LocationType
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.soundSource
import dev.slne.surf.core.paper.essentials.command.argument.soundSourceArgument
import dev.slne.surf.core.paper.essentials.command.argument.soundSourceOrAnyArgument
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.sound.SoundStop
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import kotlin.math.sqrt

/** Bounds of vanilla `playsound`. */
internal const val SOUND_MIN_VOLUME = 0f
internal const val SOUND_MIN_PITCH = 0f
internal const val SOUND_MAX_PITCH = 2f
internal const val SOUND_MIN_MIN_VOLUME = 0f
internal const val SOUND_MAX_MIN_VOLUME = 1f

/** Where and how loud one listener hears a `playsound`. */
internal data class SoundPlayback(val x: Double, val y: Double, val z: Double, val volume: Float)

/** Range of a sound with a variable range, as the client computes it. */
internal fun soundRange(volume: Float): Double = if (volume > 1f) 16.0 * volume else 16.0

/**
 * Vanilla `playsound` for one listener: within the sound's range it plays at the position with
 * [volume]; outside it is skipped (null) unless [minVolume] > 0, then it plays 2 blocks from the
 * listener in the sound's direction with [minVolume].
 */
internal fun planSoundPlayback(
    listenerX: Double, listenerY: Double, listenerZ: Double,
    soundX: Double, soundY: Double, soundZ: Double,
    volume: Float, minVolume: Float,
): SoundPlayback? {
    val dx = soundX - listenerX
    val dy = soundY - listenerY
    val dz = soundZ - listenerZ
    val distanceSquared = dx * dx + dy * dy + dz * dz
    val range = soundRange(volume)
    if (distanceSquared <= range * range) return SoundPlayback(soundX, soundY, soundZ, volume)
    if (minVolume <= 0f) return null

    val distance = sqrt(distanceSquared)
    return SoundPlayback(
        listenerX + dx / distance * 2.0,
        listenerY + dy / distance * 2.0,
        listenerZ + dz / distance * 2.0,
        minVolume,
    )
}

/**
 * `sound play <sound> [<source>] [<targets>] [<pos>] [<volume>] [<pitch>] [<minVolume>]` (vanilla
 * `playsound` order, any sound key incl. resource-pack sounds) and
 * `sound stop [<targets>] [<source>|*] [<sound>]` (vanilla `stopsound`).
 */
fun soundCommand() = commandTree("sound") {
    withPermission(CorePermissions.Essentials.SOUND_COMMAND)

    literalArgument("stop") {
        stopExecutor()

        entitySelectorArgumentManyPlayers("targets", allowEmpty = false) {
            stopExecutor()

            soundSourceOrAnyArgument("source") {
                stopExecutor()

                soundArgument("sound", useNamespacedKey = true) {
                    stopExecutor()
                }
            }
        }
    }

    literalArgument("play") {
        soundArgument("sound", useNamespacedKey = true) {
            playExecutor()

            soundSourceArgument("source") {
                playExecutor()

                entitySelectorArgumentManyPlayers("targets", allowEmpty = false) {
                    playExecutor()

                    locationArgument("pos", LocationType.PRECISE_POSITION) {
                        playExecutor()

                        floatArgument("volume", min = SOUND_MIN_VOLUME) {
                            playExecutor()

                            floatArgument("pitch", min = SOUND_MIN_PITCH, max = SOUND_MAX_PITCH) {
                                playExecutor()

                                floatArgument("minVolume", min = SOUND_MIN_MIN_VOLUME, max = SOUND_MAX_MIN_VOLUME) {
                                    playExecutor()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun CommandArguments.targetsOrSource(executor: CommandSender): Collection<Player>? =
    getOptional("targets").orElse(null) as Collection<Player>?
        ?: executor.commandSourcePlayer()?.let(::listOf)

private fun CommandSender.sendNoPlayerSource() = sendText {
    appendErrorPrefix()
    error("Dieser Befehl kann ohne Ziel nur von einem Spieler ausgeführt werden.")
}

private fun Argument<*>.stopExecutor() = anyExecutor { executor, args ->
    val targets = args.targetsOrSource(executor) ?: return@anyExecutor executor.sendNoPlayerSource()
    val source = args.soundSource("source")
    val sound = args.getOptional("sound").orElse(null) as NamespacedKey?

    val stop = when {
        sound != null && source != null -> SoundStop.namedOnSource(sound, source)
        sound != null -> SoundStop.named(sound)
        source != null -> SoundStop.source(source)
        else -> SoundStop.all()
    }
    targets.forEach { it.stopSound(stop) }

    executor.sendText {
        appendSuccessPrefix()
        if (args.getOptional("targets").isEmpty) {
            success("Alle Sounds wurden gestoppt.")
            return@sendText
        }
        success("Die Sounds von ")
        if (targets.size == 1) {
            variableValue(targets.first().name)
        } else {
            variableValue("${targets.size} Spielern")
        }
        success(" wurden gestoppt.")
    }
}

private fun Argument<*>.playExecutor() = anyExecutor { executor, args ->
    val soundKey = args["sound"] as NamespacedKey
    val source = args.soundSource("source") ?: Sound.Source.MASTER
    val targets = args.targetsOrSource(executor) ?: return@anyExecutor executor.sendNoPlayerSource()
    val pos = args.getOptional("pos").orElse(null) as Location? ?: executor.commandSourceLocation()
    val volume = args.getOptional("volume").orElse(1f) as Float
    val pitch = args.getOptional("pitch").orElse(1f) as Float
    val minVolume = args.getOptional("minVolume").orElse(0f) as Float

    var heard = 0
    for (target in targets) {
        if (pos == null) {
            // A source without a position (console): play at every target, like before.
            target.playSound(Sound.sound(soundKey, source, volume, pitch), Sound.Emitter.self())
            heard++
            continue
        }

        val listener = target.location
        val playback = planSoundPlayback(
            listener.x, listener.y, listener.z,
            pos.x, pos.y, pos.z,
            volume, minVolume,
        ) ?: continue

        target.playSound(
            Sound.sound(soundKey, source, playback.volume, pitch),
            playback.x, playback.y, playback.z,
        )
        heard++
    }

    if (heard == 0) {
        executor.sendText {
            appendErrorPrefix()
            error("Der Sound ist zu weit entfernt, um gehört zu werden.")
        }
        return@anyExecutor
    }

    executor.sendText {
        appendSuccessPrefix()
        success("Der Sound wurde für ")
        if (targets.size == 1) {
            variableValue(targets.first().name)
        } else {
            variableValue("${targets.size} Spieler")
        }
        success(" abgespielt.")
    }
}
