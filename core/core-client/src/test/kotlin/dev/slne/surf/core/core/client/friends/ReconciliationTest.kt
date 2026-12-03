package dev.slne.surf.core.core.client.friends

import java.time.OffsetDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReconciliationTest {
    private data class Row(val key: String, val createdAt: OffsetDateTime)

    private val now = OffsetDateTime.now()
    private val old = now.minusHours(1)

    private fun plan(listed: List<Row>, stored: List<Row>) =
        planReconciliation(listed, stored, Row::key, Row::createdAt, addBefore = now.minusSeconds(30))

    @Test
    fun `a list that matches the database stays untouched`() {
        val rows = listOf(Row("a", old), Row("b", old))

        assertEquals(ReconciliationPlan<Row>(emptySet(), emptyList()), plan(rows, rows))
    }

    @Test
    fun `entries the database no longer has are removed`() {
        val result = plan(listOf(Row("a", old), Row("gone", old)), listOf(Row("a", old)))

        assertEquals(setOf(Row("gone", old)), result.remove)
        assertEquals(emptyList<Row>(), result.add)
    }

    @Test
    fun `stored rows missing from the list are added`() {
        val result = plan(listOf(Row("a", old)), listOf(Row("a", old), Row("missing", old)))

        assertEquals(emptySet<Row>(), result.remove)
        assertEquals(listOf(Row("missing", old)), result.add)
    }

    @Test
    fun `a row created a moment ago is left to the server adding it`() {
        val result = plan(emptyList(), listOf(Row("new", now)))

        assertEquals(emptyList<Row>(), result.add)
    }

    @Test
    fun `duplicated entries are replaced by one stored row`() {
        val result = plan(listOf(Row("a", old), Row("a", old)), listOf(Row("a", old)))

        assertEquals(setOf(Row("a", old)), result.remove)
        assertEquals(listOf(Row("a", old)), result.add)
    }
}
