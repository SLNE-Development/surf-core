package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.MultiLiteralArgument
import dev.jorel.commandapi.executors.CommandArguments
import net.kyori.adventure.sound.Sound

/** The sound source literals of vanilla's `playsound`/`stopsound`. */
val SOUND_SOURCE_LITERALS = arrayOf(
    "master", "music", "record", "weather", "block", "hostile",
    "neutral", "player", "ambient", "voice", "ui",
)

/** `stopsound`'s literal for "every source". */
const val ANY_SOUND_SOURCE_LITERAL = "*"

/** The source of a vanilla literal, null for `*` or an unknown literal. */
fun soundSourceOfLiteral(literal: String): Sound.Source? = Sound.Source.NAMES.value(literal)

/** Reads the source literal of [nodeName]; null when absent or `*`. */
fun CommandArguments.soundSource(nodeName: String): Sound.Source? =
    (getOptional(nodeName).orElse(null) as String?)?.let(::soundSourceOfLiteral)

/** `master|music|…|ui` as vanilla literals. */
inline fun Argument<*>.soundSourceArgument(
    nodeName: String,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(MultiLiteralArgument(nodeName, *SOUND_SOURCE_LITERALS).apply(block))

/** `*|master|music|…|ui` as vanilla literals (`stopsound`). */
inline fun Argument<*>.soundSourceOrAnyArgument(
    nodeName: String,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    MultiLiteralArgument(nodeName, ANY_SOUND_SOURCE_LITERAL, *SOUND_SOURCE_LITERALS).apply(block)
)
