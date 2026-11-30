package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.floatArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.soundArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import net.kyori.adventure.sound.Sound
import org.bukkit.NamespacedKey

/**
 * `/surfcore essentials testsound <sound> [pitch] [volume]`: plays any sound key to yourself,
 * custom resource pack sounds included. Pitch 0 to 2, volume at least 0.
 */
fun testSoundAction() = PaperAdminAction(
    "testsound",
    CorePermissions.Essentials.TEST_SOUND_COMMAND,
    "Spielt einen Sound ab (auch eigene Sounds aus dem Ressourcenpaket)",
    "<sound> [pitch] [volume]",
) {
    soundArgument("sound", useNamespacedKey = true)
    floatArgument("pitch", min = 0.0f, max = 2.0f, optional = true)
    floatArgument("volume", min = 0.0f, optional = true)

    anyExecutor { sender, args ->
        val sound: NamespacedKey by args
        val pitch = args.getOptional("pitch").orElse(1.0f) as Float
        val volume = args.getOptional("volume").orElse(1.0f) as Float
        val player = sender.sourcePlayer()

        player.playSound(Sound.sound(sound, Sound.Source.MASTER, volume, pitch), Sound.Emitter.self())

        player.sendText {
            appendSuccessPrefix()
            success("Der Sound ")
            variableValue(sound.asString())
            success(" wurde erfolgreich abgespielt.")
        }
    }
}
