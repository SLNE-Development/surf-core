package dev.slne.surf.core.core.client.server

import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.server.ServerLiveness
import java.time.OffsetDateTime
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** PSE-04, PSE-05: which entries and sessions belong to a node that is gone. */
class RegistryReaperTest {
    private val reap = ServerLiveness.REAP_AFTER.inWholeMilliseconds
    private val offline = ServerLiveness.OFFLINE_AFTER.inWholeMilliseconds
    private val now = 1_000_000_000L
    private val reaper = RegistryReaper(ownName = "proxy-1")

    private fun session(proxy: String?, server: String? = "lobby-1") = PlayerSession(
        UUID.randomUUID(), "p", UUID.randomUUID(), OffsetDateTime.now(), OffsetDateTime.now(), server, proxy,
    )

    @Test
    fun `liveness thresholds`() {
        assertTrue(ServerLiveness.isAlive(now - offline + 1, now))
        assertFalse(ServerLiveness.isAlive(now - offline, now))
        assertFalse(ServerLiveness.isDead(now - reap + 1, now))
        assertTrue(ServerLiveness.isDead(now - reap, now))
        assertTrue(reap > offline)
    }

    @Test
    fun `a node that sees nobody else alive does not trust its view`() {
        // Fast clock or stale registry copy: everybody else looks dead.
        assertFalse(reaper.trustsView(mapOf("proxy-1" to now, "proxy-2" to now - reap, "lobby-1" to now - reap), now))
        assertTrue(reaper.trustsView(mapOf("proxy-2" to now - reap, "lobby-1" to now), now))
        assertFalse(reaper.trustsView(emptyMap(), now))
    }

    @Test
    fun `dead entries are those past the reap time, never the own one`() {
        val heartbeats = mapOf("proxy-1" to now - reap * 2, "proxy-2" to now - reap, "lobby-1" to now - offline)
        assertEquals(setOf("proxy-2"), reaper.deadEntries(heartbeats, now))
    }

    @Test
    fun `sessions of a dead proxy and of a dead standalone server are ghosts`() {
        val onDead = session("proxy-2")
        val onAlive = session("proxy-3")
        val own = session("proxy-1")
        val standalone = session(proxy = null, server = "build")
        val heartbeats = mapOf("proxy-2" to now - reap, "proxy-3" to now, "build" to now - reap)

        assertEquals(
            setOf(onDead, standalone),
            reaper.ghostSessions(listOf(onDead, onAlive, own, standalone), heartbeats, now).toSet(),
        )
    }

    @Test
    fun `an owner without an entry is a ghost only after it was missing for the reap time`() {
        val orphan = session("proxy-9")
        assertTrue(reaper.ghostSessions(listOf(orphan), emptyMap(), now).isEmpty())
        assertTrue(reaper.ghostSessions(listOf(orphan), emptyMap(), now + reap - 1).isEmpty())
        assertEquals(listOf(orphan), reaper.ghostSessions(listOf(orphan), emptyMap(), now + reap))
    }

    @Test
    fun `an entry that comes back resets the missing time`() {
        val orphan = session("proxy-9")
        reaper.ghostSessions(listOf(orphan), emptyMap(), now)
        reaper.ghostSessions(listOf(orphan), mapOf("proxy-9" to now + 10), now + 10)
        assertTrue(reaper.ghostSessions(listOf(orphan), emptyMap(), now + reap).isEmpty())
    }
}
