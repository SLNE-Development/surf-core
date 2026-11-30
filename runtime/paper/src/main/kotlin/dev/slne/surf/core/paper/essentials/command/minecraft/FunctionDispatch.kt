package dev.slne.surf.core.paper.essentials.command.minecraft

import java.util.*

/** Where (and as whom) a dispatched vanilla `function` call runs. */
internal data class FunctionDispatchSource(
    val dimension: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
    val entity: UUID?,
)

/**
 * Builds the console command that runs the vanilla `function` command with macro arguments
 * (`<arguments>` or `with …`) at the original source: CommandAPI cannot pass macro arguments to a
 * function, so essentials hands these forms to `minecraft:function` through the console, wrapped in
 * `execute in … positioned … rotated … [as …] run` to keep the caller's position and entity.
 */
internal fun buildFunctionDispatchCommand(
    function: String,
    macroArguments: String,
    source: FunctionDispatchSource?,
): String {
    val call = "minecraft:function ${function.trim()} ${macroArguments.trim()}".trimEnd()
    if (source == null) return call

    return buildString {
        append("execute in ").append(source.dimension)
        append(" positioned ")
        append(formatCoordinate(source.x)).append(' ')
        append(formatCoordinate(source.y)).append(' ')
        append(formatCoordinate(source.z))
        append(" rotated ")
        append(formatCoordinate(source.yaw.toDouble())).append(' ')
        append(formatCoordinate(source.pitch.toDouble()))
        source.entity?.let { append(" as ").append(it) }
        append(" run ").append(call)
    }
}

/** Plain decimal notation (no exponent) that Brigadier's coordinate parser accepts. */
private fun formatCoordinate(value: Double): String =
    String.format(Locale.ROOT, "%.6f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }
        .let { if (it == "-0") "0" else it }
