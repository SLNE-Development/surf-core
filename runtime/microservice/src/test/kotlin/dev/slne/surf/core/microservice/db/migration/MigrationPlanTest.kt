package dev.slne.surf.core.microservice.db.migration

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class MigrationPlanTest {
    private fun migration(schema: String, version: Int) =
        sqlMigration(schema, version, "migration $version", "SELECT $version")

    private val a1 = migration("a", 1)
    private val a2 = migration("a", 2)
    private val a3 = migration("a", 3)
    private val b1 = migration("b", 1)

    @Test
    fun `a fresh schema gets every migration in version order`() {
        val plan = MigrationPlan.of("a", listOf(a3, b1, a1, a2), applied = emptySet())

        assertEquals(listOf(a1, a2, a3), plan.pending)
        assertTrue(plan.outOfOrder.isEmpty())
        assertTrue(plan.unknownApplied.isEmpty())
    }

    @Test
    fun `applied versions are skipped`() {
        val plan = MigrationPlan.of("a", listOf(a1, a2, a3), applied = setOf(1, 2))

        assertEquals(listOf(a3), plan.pending)
    }

    @Test
    fun `an up to date schema has nothing to do`() {
        val plan = MigrationPlan.of("a", listOf(a1, a2), applied = setOf(1, 2))

        assertTrue(plan.pending.isEmpty())
    }

    @Test
    fun `other schemas are ignored`() {
        val plan = MigrationPlan.of("b", listOf(a1, a2, b1), applied = emptySet())

        assertEquals(listOf(b1), plan.pending)
    }

    @Test
    fun `a gap below the highest applied version still runs and is reported`() {
        val plan = MigrationPlan.of("a", listOf(a1, a2, a3), applied = setOf(1, 3))

        assertEquals(listOf(a2), plan.pending)
        assertEquals(listOf(a2), plan.outOfOrder)
    }

    @Test
    fun `versions applied by a newer build are reported`() {
        val plan = MigrationPlan.of("a", listOf(a1), applied = setOf(1, 2, 5))

        assertTrue(plan.pending.isEmpty())
        assertEquals(listOf(2, 5), plan.unknownApplied)
    }

    @Test
    fun `an applied version with another description is reported as renamed`() {
        val plan = MigrationPlan.of(
            "a", listOf(a1, a2), applied = setOf(1, 2),
            appliedDescriptions = mapOf(1 to "migration 1", 2 to "another branch's migration")
        )

        assertTrue(plan.pending.isEmpty())
        assertEquals(listOf(a2), plan.renamed)
    }

    @Test
    fun `two migrations with the same schema and version are rejected`() {
        val clash = migration("a", 2)

        val error = assertThrows<IllegalArgumentException> {
            MigrationPlan.validate(listOf(a1, a2, b1, clash))
        }
        assertTrue("a v2" in error.message!!, error.message)
    }

    @Test
    fun `the same version in different schemas is fine`() {
        MigrationPlan.validate(listOf(a1, b1))
    }

    @Test
    fun `versions start at 1`() {
        assertThrows<IllegalArgumentException> { migration("a", 0) }
    }
}
