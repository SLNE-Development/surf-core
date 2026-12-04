package dev.slne.surf.core.core.client.command

/**
 * The on/off argument every command uses (`[on|off]`). Arguments are English only
 * (docs/surf-core-merge-plan.md §5).
 */
object Toggle {
    val suggestions = listOf("on", "off")

    /** The translation key shown when the input is neither `on` nor `off`. */
    const val INVALID_KEY = "common.command.toggle-invalid"

    /** `on`/`off` (case-insensitive), nothing else (docs/command-conventions.md: no synonyms). */
    fun parse(input: String): Boolean? = when (input.lowercase()) {
        "on" -> true
        "off" -> false
        else -> null
    }
}
