package dev.slne.surf.core.core.client.transaction.command

import java.util.*

/**
 * Parses player UUIDs given as command input by external systems such as a web shop.
 *
 * Both the canonical form with dashes and the compact 32 hex digit form without dashes are
 * accepted, because shops expose either one depending on the placeholder.
 */
object PlayerUuidInput {
    private val COMPACT = Regex("[0-9a-fA-F]{32}")
    private val CANONICAL =
        Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    /**
     * Returns the UUID [raw] denotes, or `null` if it is neither a canonical nor a compact UUID.
     */
    fun parse(raw: String): UUID? {
        val input = raw.trim()

        val canonical = when {
            CANONICAL.matches(input) -> input
            COMPACT.matches(input) -> buildString(36) {
                append(input, 0, 8).append('-')
                append(input, 8, 12).append('-')
                append(input, 12, 16).append('-')
                append(input, 16, 20).append('-')
                append(input, 20, 32)
            }

            else -> return null
        }

        return UUID.fromString(canonical)
    }
}
