package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.core.common.player.redis.PlayerNetworkJoinRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkQuitRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerServerSwitchRedisEvent
import dev.slne.surf.core.core.common.player.rpc.PlayerRecord
import dev.slne.surf.redis.event.RedisEvent
import java.util.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** PSE-08, PSE-16: the presence events follow the compare-and-set on the shared session. */
class PlayerSessionLifecycleTest {
    private val store = InMemoryPlayerSessionService()
    private val published = mutableListOf<RedisEvent>()
    private val leaves = mutableListOf<UUID>()
    private val groups = mutableMapOf("lobby-1" to "lobby", "lobby-2" to "lobby", "survival-1" to "survival", "survival-2" to "survival")
    private val uuid = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        PlayerSessionLifecycle.sessions = { store }
        PlayerSessionLifecycle.publisher = { published += it }
        PlayerSessionLifecycle.groupOf = { groups[it] }
        PlayerSessionLifecycle.leaveRecorder = { leaves += it.uuid }
        PlayerSessionLifecycle.joinRecorder = { PlayerRecord(it.uuid, it.name, null, null, null, null) }
        PlayerSessionLifecycle.leaveRecordTimeout = 5.seconds
    }

    @AfterEach
    fun tearDown() {
        PlayerSessionLifecycle.sessions = { error("not in a test") }
    }

    private fun connect(server: String? = null) = runBlocking {
        PlayerSessionLifecycle.connect(uuid, "Steve", null, null, null, server, "proxy-1".takeIf { server == null }, false)
    }

    @Test
    fun `login announces nothing, the first arrival announces the join with its group`() = runBlocking {
        val session = connect()
        assertTrue(published.isEmpty())

        val arrived = PlayerSessionLifecycle.arrive(session, "lobby-1", from = null)
        assertNotNull(arrived)
        assertTrue(arrived!!.announced)
        val join = published.single() as PlayerNetworkJoinRedisEvent
        assertEquals("lobby-1", join.server)
        assertEquals("lobby", join.group)
        assertEquals(session.sessionId, join.sessionId)
    }

    @Test
    fun `a standalone connect knows its server and announces at once`() {
        val session = connect(server = "survival-1")
        assertTrue(session.announced)
        assertEquals("survival", (published.single() as PlayerNetworkJoinRedisEvent).group)
    }

    @Test
    fun `a switch after the arrival announces the switch with both groups`() = runBlocking {
        val arrived = PlayerSessionLifecycle.arrive(connect(), "lobby-1", from = null)!!
        published.clear()

        PlayerSessionLifecycle.arrive(arrived, "survival-1", from = "lobby-1")
        val switch = published.single() as PlayerServerSwitchRedisEvent
        assertEquals("lobby" to "survival", switch.fromGroup to switch.toGroup)
    }

    @Test
    fun `choosing a server stores a lost session again without announcing it`() = runBlocking {
        val session = connect()
        store.remove(session) // Redis lost it

        val updated = PlayerSessionLifecycle.switchServer(session, "lobby-1")
        assertNotNull(updated)
        assertEquals(updated, store.find(uuid))
        assertTrue(published.isEmpty())
    }

    @Test
    fun `an arrival does not bring a closed session back`() = runBlocking {
        val session = connect()
        PlayerSessionLifecycle.disconnect(session)

        assertNull(PlayerSessionLifecycle.arrive(session, "lobby-1", from = null))
        assertNull(store.find(uuid))
        assertTrue(published.isEmpty())
    }

    @Test
    fun `a stale session neither moves nor announces`() = runBlocking {
        val first = connect()
        connect() // reconnect: a newer session replaced the first one
        published.clear()

        assertNull(PlayerSessionLifecycle.arrive(first, "lobby-1", from = null))
        assertFalse(PlayerSessionLifecycle.disconnect(first))
        assertTrue(published.isEmpty())
        assertTrue(leaves.isEmpty())
    }

    @Test
    fun `the leave of an announced session is recorded and announced exactly once`() = runBlocking {
        val arrived = PlayerSessionLifecycle.arrive(connect(), "lobby-1", from = null)!!
        published.clear()

        assertTrue(PlayerSessionLifecycle.disconnect(arrived))
        assertFalse(PlayerSessionLifecycle.disconnect(arrived))
        val quit = published.single() as PlayerNetworkQuitRedisEvent
        assertEquals("lobby-1", quit.lastServer)
        assertEquals("lobby", quit.lastGroup)
        assertEquals(listOf(uuid), leaves)
    }

    @Test
    fun `a login that never reached a server leaves without an announcement`() = runBlocking {
        val session = connect()
        assertTrue(PlayerSessionLifecycle.disconnect(session))
        assertTrue(published.isEmpty())
        assertEquals(listOf(uuid), leaves)
    }

    @Test
    fun `a failing leave record or publish does not undo the removal`() = runBlocking {
        val arrived = PlayerSessionLifecycle.arrive(connect(), "lobby-1", from = null)!!
        PlayerSessionLifecycle.leaveRecorder = { error("microservice down") }
        PlayerSessionLifecycle.publisher = { error("redis down") }

        assertTrue(PlayerSessionLifecycle.disconnect(arrived))
        assertNull(store.find(uuid))
    }

    @Test
    fun `a switch away from a stopped server still names its group`() = runBlocking {
        val arrived = PlayerSessionLifecycle.arrive(connect(), "survival-1", from = null)!!
        groups.remove("survival-1") // stopped: no longer in the live registry
        published.clear()

        PlayerSessionLifecycle.arrive(arrived, "lobby-1", from = "survival-1")
        val switch = published.single() as PlayerServerSwitchRedisEvent
        assertEquals("survival" to "lobby", switch.fromGroup to switch.toGroup)
    }

    @Test
    fun `a fallback within the group of a stopped server is no group change`() = runBlocking {
        val arrived = PlayerSessionLifecycle.arrive(connect(), "survival-1", from = null)!!
        groups.remove("survival-1")
        published.clear()

        PlayerSessionLifecycle.arrive(arrived, "survival-2", from = "survival-1")
        val switch = published.single() as PlayerServerSwitchRedisEvent
        assertEquals("survival" to "survival", switch.fromGroup to switch.toGroup)
    }

    @Test
    fun `the leave from a stopped server still names its group`() = runBlocking {
        val arrived = PlayerSessionLifecycle.arrive(connect(), "survival-1", from = null)!!
        groups.remove("survival-1")
        published.clear()

        assertTrue(PlayerSessionLifecycle.disconnect(arrived))
        assertEquals("survival", (published.single() as PlayerNetworkQuitRedisEvent).lastGroup)
    }

    @Test
    fun `a newer login announces the leave of the announced session it replaced, once`() = runBlocking {
        val old = PlayerSessionLifecycle.arrive(connect(), "survival-1", from = null)!!
        published.clear()

        val newer = connect() // re-login or transfer before the old proxy removed its session
        val quit = published.single() as PlayerNetworkQuitRedisEvent
        assertEquals(old.sessionId, quit.sessionId)
        assertEquals("survival", quit.lastGroup)
        assertTrue(leaves.isEmpty()) // the player has not left: the new join is recorded already
        published.clear()

        // the old proxy's disconnect comes late: nothing more is announced for the old session
        assertFalse(PlayerSessionLifecycle.disconnect(old))
        assertTrue(published.isEmpty())

        PlayerSessionLifecycle.arrive(newer, "lobby-1", from = null)
        assertEquals(newer.sessionId, (published.single() as PlayerNetworkJoinRedisEvent).sessionId)
    }

    @Test
    fun `a newer login announces nothing for a replaced session that never arrived`() {
        connect()
        connect()
        assertTrue(published.isEmpty())
        assertTrue(leaves.isEmpty())
    }

    @Test
    fun `a hanging leave record neither holds up the disconnect nor its announcement`() = runBlocking {
        val arrived = PlayerSessionLifecycle.arrive(connect(), "lobby-1", from = null)!!
        PlayerSessionLifecycle.leaveRecorder = { awaitCancellation() } // microservice not answering
        PlayerSessionLifecycle.leaveRecordTimeout = 20.milliseconds
        published.clear()

        val removed = withTimeout(5.seconds) { PlayerSessionLifecycle.disconnect(arrived) }
        assertTrue(removed)
        assertNull(store.find(uuid))
        assertEquals(arrived.sessionId, (published.single() as PlayerNetworkQuitRedisEvent).sessionId)
    }
}
