package dev.slne.surf.core.core.client.clan.services

import java.util.*
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ClanlessCacheTest {
    private val cache = ClanlessCache(ttl = 1.minutes)
    private val player = UUID.randomUUID()
    private var loads = 0

    private fun find(result: String? = null) = runBlocking {
        cache.findOrLoad(player) { loads++; result }
    }

    @Test
    fun `a clanless player is looked up only once`() {
        assertNull(find())
        assertNull(find())

        assertEquals(1, loads)
        assertTrue(cache.isClanless(player))
    }

    @Test
    fun `a player in a clan is not remembered as clanless`() {
        assertEquals("clan", find("clan"))
        assertEquals("clan", find("clan"))

        assertEquals(2, loads)
        assertFalse(cache.isClanless(player))
    }

    @Test
    fun `a clan change makes the next lookup ask again`() {
        find()
        cache.forget(listOf(player))

        assertEquals("clan", find("clan"))
        assertEquals(2, loads)
    }

    @Test
    fun `a lookup overlapping a clan change does not store its outdated answer`() {
        runBlocking {
            cache.findOrLoad(player) {
                // The player joins a clan elsewhere while this lookup is running.
                cache.forget(listOf(player))
                null
            }
        }

        assertFalse(cache.isClanless(player))
    }

    @Test
    fun `clearing forgets every clanless player`() {
        find()
        cache.clear()

        assertFalse(cache.isClanless(player))
    }
}
