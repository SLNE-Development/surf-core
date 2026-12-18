package dev.slne.surf.core.velocity.player

import dev.slne.surf.core.core.common.player.PlayerSession
import java.time.OffsetDateTime
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StaleSessionsTest {
    @Test
    fun `sessions of open connections are kept`() {
        val session = session("proxy01")
        assertEquals(emptyList<PlayerSession>(), staleSessions(listOf(session), "proxy01", setOf(session.sessionId)))
    }

    @Test
    fun `a session left behind by an earlier connection is stale although the player is online`() {
        val old = session("proxy01")
        assertEquals(listOf(old), staleSessions(listOf(old), "proxy01", setOf(UUID.randomUUID())))
    }

    @Test
    fun `sessions of other proxies and standalone servers are not this proxy's business`() {
        val sessions = listOf(session("proxy02"), session(null))
        assertEquals(emptyList<PlayerSession>(), staleSessions(sessions, "proxy01", emptySet()))
    }

    private fun session(proxy: String?) = PlayerSession(
        uuid = UUID.randomUUID(),
        name = "Player",
        sessionId = UUID.randomUUID(),
        connectedSince = OffsetDateTime.now(),
        firstSeen = OffsetDateTime.now(),
        currentProxyName = proxy,
    )
}
