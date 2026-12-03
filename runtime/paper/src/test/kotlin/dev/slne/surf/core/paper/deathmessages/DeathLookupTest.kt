package dev.slne.surf.core.paper.deathmessages

import dev.slne.surf.core.core.common.deathmessages.rpc.DeathQuery
import dev.slne.surf.core.paper.deathmessages.command.subcommand.DeathLookupFilter
import dev.slne.surf.core.paper.deathmessages.command.subcommand.LookupArguments
import dev.slne.surf.core.paper.deathmessages.database.service.DeathLookupService
import java.util.*
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DeathLookupTest {

    @Test
    fun `durations parse strictly`() {
        assertEquals(2.hours, LookupArguments.duration("2h"))
        assertEquals(7.days, LookupArguments.duration("1W"))
        assertEquals(1.days + 12.hours, LookupArguments.duration("1d12h"))
        assertEquals(30.minutes, LookupArguments.duration(" 30m "))
        for (bad in listOf("abc", "2x5h", "5", "h", "0m", "-1h", "")) assertNull(LookupArguments.duration(bad), bad)
    }

    @Test
    fun `radius, limit and page are checked`() {
        assertEquals(30.0, LookupArguments.radius("30"))
        for (bad in listOf("x", "-5", "0", "NaN", "Infinity", "1000000")) assertNull(LookupArguments.radius(bad), bad)

        assertEquals(1, LookupArguments.limit("-3"))
        assertEquals(DeathQuery.MAX_LIMIT, LookupArguments.limit("100000"))
        assertEquals(20, LookupArguments.limit("20"))
        assertNull(LookupArguments.limit("many"))

        assertEquals(2, LookupArguments.page("2"))
        assertNull(LookupArguments.page("0"))

        assertNull(LookupArguments.server("ALL"))
        assertEquals("lobby01", LookupArguments.server("lobby01"))
    }

    @Test
    fun `the database does the filtering, without inventories`() {
        val world = UUID.randomUUID()
        val local = listOf(world, UUID.randomUUID())
        val filter = DeathLookupFilter(
            playerUuid = null, after = null, radius = 30.0, centerX = 1.0, centerY = 2.0, centerZ = 3.0,
            worldUuid = world, server = "event01", limit = 9_999,
        )

        val query = DeathLookupService.query(filter, "event01", local)

        assertEquals("event01", query.server)
        assertEquals(local, query.legacyWorlds, "deaths without a server count as this server's in its worlds")
        assertEquals(world, query.worldUuid)
        assertEquals(30.0, query.radius)
        assertEquals(DeathQuery.MAX_LIMIT, query.limit)
        assertFalse(query.withItems)

        val everywhere = DeathLookupService.query(filter.copy(server = null, worldUuid = null, radius = null), "event01", local)
        assertNull(everywhere.server)
        assertEquals(emptyList<UUID>(), everywhere.legacyWorlds)

        // another server's search must not pick up this server's old deaths
        val other = DeathLookupService.query(filter.copy(server = "lobby02", worldUuid = null, radius = null), "event01", local)
        assertEquals("lobby02", other.server)
        assertEquals(emptyList<UUID>(), other.legacyWorlds)
    }
}
