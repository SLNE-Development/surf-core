package dev.slne.surf.core.core.client.server

import dev.slne.surf.core.core.client.player.InMemoryPlayerSessionService
import dev.slne.surf.core.core.client.player.PlayerSessionLifecycle
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkQuitRedisEvent
import dev.slne.surf.redis.event.RedisEvent
import java.time.OffsetDateTime
import java.util.*
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Closing ghost sessions is bounded even when the microservice does not answer (review). */
class CloseSessionsTest {
    private val store = InMemoryPlayerSessionService()
    private val published = CopyOnWriteArrayList<RedisEvent>()

    @BeforeEach
    fun setUp() {
        PlayerSessionLifecycle.sessions = { store }
        PlayerSessionLifecycle.publisher = { published += it }
        PlayerSessionLifecycle.groupOf = { null }
        PlayerSessionLifecycle.leaveRecorder = { awaitCancellation() } // microservice not answering
        PlayerSessionLifecycle.leaveRecordTimeout = 50.milliseconds
    }

    @AfterEach
    fun tearDown() {
        PlayerSessionLifecycle.sessions = { error("not in a test") }
        PlayerSessionLifecycle.leaveRecordTimeout = 5.seconds
    }

    private fun session() = PlayerSession(
        uuid = UUID.randomUUID(),
        name = "p",
        sessionId = UUID.randomUUID(),
        connectedSince = OffsetDateTime.now(),
        firstSeen = OffsetDateTime.now(),
        currentServerName = "lobby-1",
        currentProxyName = "proxy-dead",
        announced = true,
    )

    @Test
    fun `ghost sessions are all closed and announced although no leave record answers`() = runBlocking {
        val ghosts = List(64) { session() }
        ghosts.forEach { store.put(it) }

        // 64 sessions at 50 ms each would take 3.2 s one by one
        withTimeout(2.seconds) { ServerHeartbeat.closeSessions(ghosts, "test") }

        assertTrue(store.sessions.isEmpty())
        assertEquals(ghosts.map { it.sessionId }.toSet(), published.map { (it as PlayerNetworkQuitRedisEvent).sessionId }.toSet())
    }
}
