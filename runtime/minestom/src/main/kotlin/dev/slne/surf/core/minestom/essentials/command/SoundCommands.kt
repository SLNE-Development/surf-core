package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.FloatArgument
import dev.slne.surf.api.minestom.command.argument.SoundArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.floatArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.locationArgument
import dev.slne.surf.api.minestom.command.dsl.multiLiteralArgument
import dev.slne.surf.api.minestom.command.dsl.playersArgument
import dev.slne.surf.api.minestom.command.dsl.soundArgument
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.sound.SoundStop
import net.minestom.server.command.CommandSender
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.sound.SoundEvent

private val SOURCES = Sound.Source.entries.map { Sound.Source.NAMES.key(it)!! }.toTypedArray()

/** `/sound stop [targets]` and `/sound play <sound> [source] [targets] [location] [volume] [pitch]`. */
fun soundCommand() = commandTree("sound") {
    withPermission(CorePermissions.Essentials.SOUND_COMMAND)

    literalArgument("stop") {
        anyExecutor { sender, _ ->
            sender.requirePlayer().stopSound(SoundStop.all())
            sender.sendText {
                appendSuccessPrefix()
                success("Alle Sounds wurden gestoppt.")
            }
        }
        playersArgument("targets") {
            anyExecutor { sender, args ->
                val targets: List<Player> = args.get("targets")
                targets.forEach { it.stopSound(SoundStop.all()) }
                sender.sendText {
                    appendSuccessPrefix()
                    success("Die Sounds von ")
                    if (targets.size == 1) variableValue(targets.first().username) else variableValue("${targets.size} Spielern")
                    success(" wurden gestoppt.")
                }
            }
        }
    }

    literalArgument("play") {
        soundArgument("sound") {
            anyExecutor { sender, args -> playSound(sender, args, self = true) }
            multiLiteralArgument("source", *SOURCES) {
                anyExecutor { sender, args -> playSound(sender, args, self = true) }
                playersArgument("targets") {
                    anyExecutor { sender, args -> playSound(sender, args, self = false) }
                    locationArgument("location") {
                        anyExecutor { sender, args -> playSound(sender, args, self = false) }
                        floatArgument("volume", min = 0f) {
                            floatArgument("pitch", min = 0f, max = 2f) {
                                anyExecutor { sender, args -> playSound(sender, args, self = false) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun playSound(sender: CommandSender, args: CommandArguments, self: Boolean) {
    val soundEvent: SoundEvent = args.get("sound")
    val source = args.getOptional<String>("source")?.let { Sound.Source.NAMES.value(it) } ?: Sound.Source.MASTER
    val sound = Sound.sound(soundEvent, source, args.getOptional<Float>("volume") ?: 1f, args.getOptional<Float>("pitch") ?: 1f)
    val location = args.getOptional<Vec>("location")
    val targets: List<Player> = if (self) listOf(sender.requirePlayer()) else args.get("targets")

    for (target in targets) {
        if (location != null) target.playSound(sound, location.x(), location.y(), location.z())
        else target.playSound(sound, Sound.Emitter.self())
    }

    if (!self) {
        sender.sendText {
            appendSuccessPrefix()
            success("Der Sound wurde für ")
            if (targets.size == 1) variableValue(targets.first().username) else variableValue("${targets.size} Spieler")
            success(" abgespielt.")
        }
    }
}

/** `/surfcore essentials testsound <sound> [pitch] [volume]`. */
internal fun CommandAPICommand.configureTestSound() {
    withArguments(
        SoundArgument("sound"),
        FloatArgument("pitch", min = 0f, max = 2f).setOptional(optional = true),
        FloatArgument("volume", min = 0f).setOptional(optional = true),
    )
    anyExecutor { sender, args ->
        val player = sender.requirePlayer()
        val soundEvent: SoundEvent = args.get("sound")
        player.playSound(
            Sound.sound(soundEvent, Sound.Source.MASTER, args.getOptional<Float>("volume") ?: 1f, args.getOptional<Float>("pitch") ?: 1f),
            Sound.Emitter.self()
        )

        player.sendText {
            appendSuccessPrefix()
            success("Der Sound ")
            variableValue(soundEvent.key().asString())
            success(" wurde erfolgreich abgespielt.")
        }
    }
}
