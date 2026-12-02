package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.MultiLiteralArgument
import dev.jorel.commandapi.executors.CommandArguments
import org.bukkit.Difficulty

/** The literals of vanilla's `difficulty` command. */
val DIFFICULTY_LITERALS = arrayOf("peaceful", "easy", "normal", "hard")

/** The difficulty of a vanilla literal (`peaceful`, `easy`, `normal`, `hard`), or null. */
fun difficultyOfLiteral(literal: String): Difficulty? =
    Difficulty.entries.firstOrNull { it.name.equals(literal, ignoreCase = true) }

/** The vanilla literal of [difficulty]. */
fun Difficulty.literal(): String = name.lowercase()

/** Reads the difficulty literal of the node [nodeName]. */
fun CommandArguments.difficulty(nodeName: String): Difficulty =
    difficultyOfLiteral(get(nodeName) as String)
        ?: error("Unknown difficulty literal for $nodeName")

inline fun Argument<*>.difficultyArgument(
    nodeName: String,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(MultiLiteralArgument(nodeName, *DIFFICULTY_LITERALS).apply(block))

inline fun CommandTree.difficultyArgument(
    nodeName: String,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(MultiLiteralArgument(nodeName, *DIFFICULTY_LITERALS).apply(block))
