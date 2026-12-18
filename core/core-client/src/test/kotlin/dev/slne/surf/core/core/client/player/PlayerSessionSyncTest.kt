package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import it.unimi.dsi.fastutil.objects.Object2IntMap
import java.time.OffsetDateTime
import java.util.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlayerSessionSyncTest {
    private val service = FakeSessions()
    private val session = session()

    @Test
    fun `a session lost in redis is stored again`() = runBlocking {
        assertTrue(service.reassert(session))
        assertEquals(session, service.remote[session.uuid])
    }

    @Test
    fun `a diverged copy of the same connection is overwritten`() = runBlocking {
        service.remote[session.uuid] = session.copy(currentServerName = "old")
        val updated = session.copy(currentServerName = "new")

        assertTrue(service.reassert(updated))
        assertEquals(updated, service.remote[session.uuid])
    }

    @Test
    fun `the session of another connection is left alone`() = runBlocking {
        val newer = session.copy(sessionId = UUID.randomUUID())
        service.remote[session.uuid] = newer

        assertFalse(service.reassert(session))
        assertEquals(newer, service.remote[session.uuid])
    }

    @Test
    fun `a synced session is ready without asking for a resync`() = runBlocking {
        service.remote[session.uuid] = session
        service.local[session.uuid] = session
        var asked = 0

        assertEquals(SessionAvailability.READY, service.awaitSession(session.uuid, 1.seconds) { asked++ })
        assertEquals(0, asked)
    }

    @Test
    fun `a missing session is asked for once and then accepted`() = runBlocking {
        var asked = 0
        val result = service.awaitSession(session.uuid, 5.seconds) {
            asked++
            service.remote[session.uuid] = session
            service.local[session.uuid] = session
        }

        assertEquals(SessionAvailability.READY, result)
        assertEquals(1, asked)
    }

    @Test
    fun `a session that stays missing is told apart from a slow local copy`() = runBlocking {
        var asked = 0
        assertEquals(
            SessionAvailability.MISSING_IN_REDIS,
            service.awaitSession(session.uuid, 200.milliseconds) { asked++ },
        )
        assertEquals(1, asked)

        service.remote[session.uuid] = session
        assertEquals(
            SessionAvailability.NOT_SYNCED,
            service.awaitSession(session.uuid, 200.milliseconds) { },
        )
    }

    private fun session() = PlayerSession(
        uuid = UUID.randomUUID(),
        name = "Player",
        sessionId = UUID.randomUUID(),
        connectedSince = OffsetDateTime.now(),
        firstSeen = OffsetDateTime.now(),
        currentProxyName = "proxy01",
    )

    private class FakeSessions : PlayerSessionService {
        val remote = hashMapOf<UUID, PlayerSession>()
        val local = hashMapOf<UUID, PlayerSession>()

        override val sessions: Collection<PlayerSession> get() = local.values
        override fun find(uuid: UUID) = local[uuid]
        override fun findByName(name: String) = local.values.firstOrNull { it.name == name }
        override suspend fun findRemote(uuid: UUID) = remote[uuid]
        override suspend fun put(session: PlayerSession) {
            remote[session.uuid] = session
        }

        override suspend fun putIfAbsent(session: PlayerSession) = remote.putIfAbsent(session.uuid, session)
        override suspend fun replace(expected: PlayerSession, updated: PlayerSession) =
            remote.replace(expected.uuid, expected, updated)

        override suspend fun remove(session: PlayerSession) = remote.remove(session.uuid, session)
        override fun countsByServer(): Object2IntMap<String> = throw UnsupportedOperationException()
        override fun countsByProxy(): Object2IntMap<String> = throw UnsupportedOperationException()
    }
}
