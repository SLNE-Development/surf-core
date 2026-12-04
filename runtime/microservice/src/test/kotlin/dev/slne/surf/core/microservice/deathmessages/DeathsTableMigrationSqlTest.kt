package dev.slne.surf.core.microservice.deathmessages

import dev.slne.surf.core.microservice.deathmessages.table.DeathsTableMigrationSql
import kotlin.time.Duration.Companion.days
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class DeathsTableMigrationSqlTest {
    private val sql = DeathsTableMigrationSql("surf-death-messages")

    @Test
    fun `the server column and the indexes are added idempotently`() {
        val statements = sql.statements
        assertEquals(
            "ALTER TABLE \"surf-death-messages\".\"death_deaths\" ADD COLUMN IF NOT EXISTS server varchar(64)",
            statements.first(),
        )
        assertTrue(statements.drop(1).all { it.startsWith("CREATE INDEX IF NOT EXISTS ") }, statements.toString())
        assertTrue(
            "CREATE INDEX IF NOT EXISTS \"death_deaths_player_died_at\" ON \"surf-death-messages\".\"death_deaths\" (player_uuid, died_at DESC)" in statements,
            statements.toString(),
        )
        assertTrue(statements.any { "(server, died_at DESC)" in it })
        assertTrue(statements.any { "(world_uuid, died_at DESC)" in it })
    }

    @Test
    fun `retention is off unless configured`() {
        assertNull(DeathMessagesMicroserviceModule.parseRetention(null))
        assertNull(DeathMessagesMicroserviceModule.parseRetention("  "))
        assertEquals(90.days, DeathMessagesMicroserviceModule.parseRetention("90d"))
        assertThrows<IllegalArgumentException> { DeathMessagesMicroserviceModule.parseRetention("soon") }
        assertThrows<IllegalArgumentException> { DeathMessagesMicroserviceModule.parseRetention("-1d") }
    }
}
