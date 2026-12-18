package dev.slne.surf.core.core.common.event

import dev.slne.surf.core.api.player.event.SurfPlayerGlobalConnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerGlobalDisconnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerGroupConnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerGroupDisconnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerServerSwitchEvent
import dev.slne.surf.core.api.server.event.SurfServerStoppingEvent
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkJoinRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkQuitRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerServerSwitchRedisEvent
import dev.slne.surf.core.launcher.api.redis.ServerLifecycleRedisEvent
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** PSE-16: the API events of each wire event, in order. */
class NetworkEventRelayTest {
    private val uuid = UUID.randomUUID()
    private val session = UUID.randomUUID()

    private fun types(events: List<Any>) = events.map { it::class }

    @Test
    fun `a join is the global connect followed by the group connect`() {
        val events = NetworkEventRelay.presenceEvents(
            PlayerNetworkJoinRedisEvent(uuid, "Steve", session, "proxy-1", "lobby-1", "lobby", false)
        )
        assertEquals(listOf(SurfPlayerGlobalConnectEvent::class, SurfPlayerGroupConnectEvent::class), types(events))
        assertEquals("lobby", (events[1] as SurfPlayerGroupConnectEvent).group)
    }

    @Test
    fun `a quit leaves the group before the network`() {
        val events = NetworkEventRelay.presenceEvents(
            PlayerNetworkQuitRedisEvent(uuid, "Steve", session, "proxy-1", "lobby-1", "lobby")
        )
        assertEquals(listOf(SurfPlayerGroupDisconnectEvent::class, SurfPlayerGlobalDisconnectEvent::class), types(events))
    }

    @Test
    fun `a switch within a group fires no group event`() {
        val events = NetworkEventRelay.presenceEvents(
            PlayerServerSwitchRedisEvent(uuid, "Steve", session, "lobby-1", "lobby", "lobby-2", "lobby")
        )
        assertEquals(listOf(SurfPlayerServerSwitchEvent::class), types(events))
    }

    @Test
    fun `a switch between groups is wrapped in group disconnect and connect`() {
        val events = NetworkEventRelay.presenceEvents(
            PlayerServerSwitchRedisEvent(uuid, "Steve", session, "lobby-1", "lobby", "survival-1", "survival")
        )
        assertEquals(
            listOf(
                SurfPlayerGroupDisconnectEvent::class,
                SurfPlayerServerSwitchEvent::class,
                SurfPlayerGroupConnectEvent::class,
            ),
            types(events),
        )
        assertEquals("lobby", (events[0] as SurfPlayerGroupDisconnectEvent).group)
        assertEquals("survival", (events[2] as SurfPlayerGroupConnectEvent).group)
    }

    @Test
    fun `unknown groups fire only the global events`() {
        val events = NetworkEventRelay.presenceEvents(
            PlayerNetworkJoinRedisEvent(uuid, "Steve", session, null, "build", null, false)
        )
        assertEquals(listOf(SurfPlayerGlobalConnectEvent::class), types(events))
    }

    @Test
    fun `lifecycle phases map to their events`() {
        val event = NetworkEventRelay.lifecycleEvent(ServerLifecycleRedisEvent("lobby-1", ServerLifecycleRedisEvent.Phase.STOPPING))
        assertTrue(event is SurfServerStoppingEvent)
        assertEquals("lobby-1", (event as SurfServerStoppingEvent).serverName)
    }
}
