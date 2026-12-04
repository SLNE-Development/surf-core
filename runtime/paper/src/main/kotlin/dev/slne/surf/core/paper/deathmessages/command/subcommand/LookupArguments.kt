package dev.slne.surf.core.paper.deathmessages.command.subcommand

import dev.slne.surf.core.core.common.deathmessages.rpc.DeathQuery
import java.time.OffsetDateTime
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The values of `/death lookup`, parsed strictly: a value that does not parse is an error, never a
 * filter left out silently.
 */
object LookupArguments {
    /** Results when `--limit` is not given. */
    const val DEFAULT_LIMIT = 50

    /** The largest `--radius`. */
    const val MAX_RADIUS = 100_000.0

    /** `--server all`: every server. */
    const val ALL_SERVERS = "all"

    private val durationPart = Regex("""(\d{1,9})([smhdw])""", RegexOption.IGNORE_CASE)
    private val durationText = Regex("""(?:\d{1,9}[smhdw])+""", RegexOption.IGNORE_CASE)

    /** `--time`: `30m`, `2h`, `7d`, `1w`, also combined (`1d12h`); `null` when it does not parse. */
    fun duration(text: String): Duration? {
        val trimmed = text.trim()
        if (!durationText.matches(trimmed)) return null
        return durationPart.findAll(trimmed).fold(Duration.ZERO) { total, match ->
            val value = match.groupValues[1].toLong()
            total + when (match.groupValues[2].lowercase()) {
                "s" -> value.seconds
                "m" -> value.minutes
                "h" -> value.hours
                "d" -> value.days
                else -> (value * 7).days
            }
        }.takeIf { it.isPositive() }
    }

    /** `--radius`: a positive number of blocks up to [MAX_RADIUS]; `null` otherwise. */
    fun radius(text: String): Double? =
        text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it <= MAX_RADIUS }

    /** `--limit`: a whole number, kept within 1..[DeathQuery.MAX_LIMIT]; `null` when it is none. */
    fun limit(text: String): Int? = text.trim().toIntOrNull()?.coerceIn(1, DeathQuery.MAX_LIMIT)

    /** `--page`: a whole number from 1; `null` otherwise. */
    fun page(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it >= 1 }

    /** `--server`: `null` for [ALL_SERVERS], else the server name. */
    fun server(text: String): String? = text.trim().takeUnless { it.equals(ALL_SERVERS, ignoreCase = true) }
}

/**
 * What `/death lookup` searches for. Bukkit-free, see [DeathLookupService.query][dev.slne.surf.core.paper.deathmessages.database.service.DeathLookupService.query].
 *
 * @property server only deaths on this server; `null` for every server
 */
data class DeathLookupFilter(
    val playerUuid: UUID?,
    val after: OffsetDateTime?,
    val radius: Double?,
    val centerX: Double,
    val centerY: Double,
    val centerZ: Double,
    val worldUuid: UUID?,
    val server: String?,
    val limit: Int = LookupArguments.DEFAULT_LIMIT,
)
