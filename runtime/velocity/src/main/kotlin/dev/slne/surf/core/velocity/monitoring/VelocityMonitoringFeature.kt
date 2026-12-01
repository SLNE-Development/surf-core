package dev.slne.surf.core.velocity.monitoring

import com.velocitypowered.api.event.PostOrder
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.player.ServerConnectedEvent
import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.core.client.monitoring.MonitoringClient
import dev.slne.surf.core.core.common.monitoring.SurfMetrics
import dev.slne.surf.core.core.common.monitoring.SurfMonitoring
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.core.surfServerConfig
import dev.slne.surf.core.velocity.plugin
import io.micrometer.core.instrument.Tags
import java.util.concurrent.ConcurrentHashMap

/**
 * Monitoring on Velocity (docs/monitoring.md): logs to Loki and `/metrics` with the players of
 * the proxy, players per backend, network joins and quits and server switches.
 */
object VelocityMonitoringFeature : VelocityFeature {
    override val id = SurfMonitoring.FEATURE

    private val backends = ConcurrentHashMap.newKeySet<String>()

    /** Starts monitoring once the proxy's config (its name) is read. */
    fun install() {
        SurfMonitoring.install("velocity", surfServerConfig.serverName, surfServerConfig.serverCategory)
    }

    override suspend fun onLoad() {
        MonitoringClient.load()
    }

    override suspend fun onEnable() {
        val proxy = plugin.proxy
        MonitoringClient.enable { proxy.allPlayers.map { it.uniqueId } }
        proxy.allServers.forEach { trackBackend(it.serverInfo.name) }
        plugin.eventManager.register(plugin, Listener)
        // The proxy runs the queues; backends would only repeat the same series.
        MonitoringClient.startQueueSampler()
    }

    override suspend fun onDisable() {
        runCatching { plugin.eventManager.unregisterListener(plugin, Listener) }
        MonitoringClient.disable()
    }

    override suspend fun onNetworkJoin(player: Player, serverName: String) = SurfMetrics.playerJoined()
    override suspend fun onNetworkQuit(player: Player) = SurfMetrics.playerQuit()

    private fun trackBackend(name: String) {
        if (!backends.add(name)) return
        SurfMetrics.gauge("proxy.backend.players", Tags.of("backend", name)) {
            plugin.proxy.getServer(name).map { it.playersConnected.size }.orElse(0)
        }
    }

    object Listener {
        @Subscribe(order = PostOrder.LAST)
        fun onServerConnected(event: ServerConnectedEvent) {
            val backend = event.server.serverInfo.name
            trackBackend(backend)
            if (event.previousServer.isPresent) {
                SurfMetrics.counter("proxy.server.switches", Tags.of("backend", backend)).increment()
            }
        }
    }
}
