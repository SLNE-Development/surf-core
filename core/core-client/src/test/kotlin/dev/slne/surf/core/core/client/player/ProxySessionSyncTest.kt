package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.core.common.player.PlayerSession
import java.time.OffsetDateTime
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** PSE-07, PSE-12: the proxy's session repair. */
class ProxySessionSyncTest {
    private val now = OffsetDateTime.now()

    private fun session(proxy: String = "proxy-1", age: Long = 120) = PlayerSession(
        UUID.randomUUID(), "p", UUID.randomUUID(), now.minusSeconds(age), now, "lobby-1", proxy,
    )

    @Test
    fun `an untracked old session of this proxy is stale`() {
        val stale = session()
        assertEquals(listOf(stale), ProxySessionSync.staleSessions(listOf(stale), "proxy-1", emptySet(), now))
    }

    @Test
    fun `a session in the middle of a login is not stale`() {
        val young = session(age = 5)
        assertTrue(ProxySessionSync.staleSessions(listOf(young), "proxy-1", emptySet(), now).isEmpty())
    }

    @Test
    fun `tracked sessions and sessions of other proxies are not stale`() {
        val tracked = session()
        val other = session(proxy = "proxy-2")
        assertTrue(
            ProxySessionSync.staleSessions(listOf(tracked, other), "proxy-1", setOf(tracked.sessionId), now).isEmpty()
        )
    }

    @Test
    fun `only sessions whose player has no stored session at all are restored`() {
        val lost = session()
        val takenOver = session()
        val stored = mapOf(takenOver.uuid to session(proxy = "proxy-2"))
        assertEquals(listOf(lost), ProxySessionSync.missingSessions(listOf(lost, takenOver), stored::get))
    }
}
