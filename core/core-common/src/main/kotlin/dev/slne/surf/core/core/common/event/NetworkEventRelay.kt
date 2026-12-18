package dev.slne.surf.core.core.common.event

import dev.slne.surf.api.core.event.SurfSyncEvent
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.player.event.SurfPlayerGlobalConnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerGlobalDisconnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerGroupConnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerGroupDisconnectEvent
import dev.slne.surf.core.api.player.event.SurfPlayerServerSwitchEvent
import dev.slne.surf.core.api.server.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.server.event.SurfServerStartEvent
import dev.slne.surf.core.api.server.event.SurfServerStoppingEvent
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkJoinRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkQuitRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerPresenceRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerServerSwitchRedisEvent
import dev.slne.surf.core.launcher.api.redis.ServerLifecycleRedisEvent
import dev.slne.surf.redis.event.OnRedisEvent

/**
 * Turns the network events arriving over Redis into the surf-api events of the plugin API
 * (`dev.slne.surf.core.api.player.event`, `dev.slne.surf.core.api.server.event`) and calls them on
 * this node's surf-api event bus. Subscribed once per process by the core client.
 */
object NetworkEventRelay {
    private val log = logger()

    @OnRedisEvent
    fun onNetworkJoin(event: PlayerNetworkJoinRedisEvent) = callAll(presenceEvents(event))

    @OnRedisEvent
    fun onNetworkQuit(event: PlayerNetworkQuitRedisEvent) = callAll(presenceEvents(event))

    @OnRedisEvent
    fun onServerSwitch(event: PlayerServerSwitchRedisEvent) = callAll(presenceEvents(event))

    @OnRedisEvent
    fun onServerLifecycle(event: ServerLifecycleRedisEvent) = callAll(listOf(lifecycleEvent(event)))

    /** The API events of [event], in the order they are fired. */
    fun presenceEvents(event: PlayerPresenceRedisEvent): List<SurfSyncEvent> = when (event) {
        is PlayerNetworkJoinRedisEvent -> listOfNotNull(
            SurfPlayerGlobalConnectEvent(event.uuid, event.name, event.sessionId, event.proxy, event.server, event.transferred),
            event.group?.let { SurfPlayerGroupConnectEvent(event.uuid, event.name, event.sessionId, it, event.server) },
        )

        is PlayerNetworkQuitRedisEvent -> listOfNotNull(
            event.lastGroup?.let { group ->
                event.lastServer?.let { SurfPlayerGroupDisconnectEvent(event.uuid, event.name, event.sessionId, group, it) }
            },
            SurfPlayerGlobalDisconnectEvent(event.uuid, event.name, event.sessionId, event.proxy, event.lastServer),
        )

        is PlayerServerSwitchRedisEvent -> {
            val groupChanged = event.fromGroup != event.toGroup
            listOfNotNull(
                event.fromGroup?.takeIf { groupChanged }
                    ?.let { SurfPlayerGroupDisconnectEvent(event.uuid, event.name, event.sessionId, it, event.from) },
                SurfPlayerServerSwitchEvent(event.uuid, event.name, event.sessionId, event.from, event.to),
                event.toGroup?.takeIf { groupChanged }
                    ?.let { SurfPlayerGroupConnectEvent(event.uuid, event.name, event.sessionId, it, event.to) },
            )
        }
    }

    /** The API event of [event]. */
    fun lifecycleEvent(event: ServerLifecycleRedisEvent): SurfSyncEvent = when (event.phase) {
        ServerLifecycleRedisEvent.Phase.STARTING -> SurfServerStartEvent(event.serverName)
        ServerLifecycleRedisEvent.Phase.ONLINE -> SurfServerOnlineEvent(event.serverName)
        ServerLifecycleRedisEvent.Phase.STOPPING -> SurfServerStoppingEvent(event.serverName)
    }

    private fun callAll(events: List<SurfSyncEvent>) {
        for (event in events) {
            // The surf-api bus isolates failing handlers; this guards against a failing bus.
            try {
                event.call()
            } catch (e: Exception) {
                log.atWarning().withCause(e).log("Failed to call %s", event::class.simpleName)
            } catch (e: LinkageError) {
                // No surf-api event bus in this process (ServiceLoader found none): nobody can
                // listen here, so the events are dropped instead of breaking the Redis listener.
                log.atWarning().atMostEvery(1, java.util.concurrent.TimeUnit.MINUTES).withCause(e)
                    .log("surf-api event bus unavailable, dropping %s", event::class.simpleName)
            }
        }
    }
}
