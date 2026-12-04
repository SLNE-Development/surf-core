package dev.slne.surf.core.microservice.playtime.streak

import java.time.LocalDate
import java.time.ZoneId

/**
 * The time zone of the login streak's day boundary. The microservice decides which day a login
 * belongs to, so servers with different clocks or zones cannot disagree about it.
 *
 * Set with `SURF_CORE_PLAYTIME_ZONE` (an IANA zone id such as `Europe/Berlin`, the default). It
 * should be the zone the game servers run in, because the login days of the stored sessions are
 * taken from their start times, which the servers record in their local time.
 */
object PlaytimeClock {
    const val ZONE_ENV = "SURF_CORE_PLAYTIME_ZONE"

    val zone: ZoneId = parseZone(System.getenv(ZONE_ENV))

    fun today(): LocalDate = LocalDate.now(zone)

    internal fun parseZone(value: String?): ZoneId =
        value?.trim()?.takeIf { it.isNotEmpty() }?.let(ZoneId::of) ?: ZoneId.of("Europe/Berlin")
}
