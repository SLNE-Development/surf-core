package dev.slne.surf.core.velocity.server

import dev.slne.surf.core.velocity.server.ProxyDistribution.Target
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ProxyDistributionTest {

    @Test
    fun `players spread over every target by free places`() {
        val players = (1..6).toList()
        val assignment = ProxyDistribution.assign(players, listOf(Target("a", 10), Target("b", 10), Target("c", 1)))

        val perTarget = assignment.values.groupingBy { it }.eachCount()
        // c, with the least room, only gets players once the others are down to its level.
        assertEquals(mapOf("a" to 3, "b" to 3), perTarget)
    }

    @Test
    fun `no target goes over its capacity`() {
        val assignment = ProxyDistribution.assign((1..5).toList(), listOf(Target("a", 2), Target("b", 1)))

        assertEquals(2, assignment.values.count { it == "a" })
        assertEquals(1, assignment.values.count { it == "b" })
        assertEquals(2, assignment.values.count { it == null })
    }

    @Test
    fun `full or missing targets take nobody`() {
        val assignment = ProxyDistribution.assign(listOf(1), listOf(Target("a", 0), Target("b", -3)))

        assertNull(assignment[1])
    }
}
