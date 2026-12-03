package dev.slne.surf.core.minestom.monitoring

import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.core.client.monitoring.MonitoringClient
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.core.surfServerConfig
import dev.slne.surf.monitoring.metrics.SurfMetrics
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerCommandEvent
import net.minestom.server.event.player.PlayerDeathEvent
import net.minestom.server.event.server.ServerListPingEvent
import net.minestom.server.event.server.ServerTickMonitorEvent

/**
 * Monitoring on Minestom (docs/monitoring.md): logs to Loki and `/metrics` with players, ping,
 * the tick time (`surf_core_minestom_tick_seconds`, last tick in milliseconds as a gauge),
 * instances, chunks and entities, and server events (logins, pings, commands, deaths).
 */
object MinestomMonitoringFeature : MinestomFeature {
    override val id = CoreMonitoring.FEATURE

    @Volatile
    private var lastTickMillis = Double.NaN
    private var events: EventNode<Event>? = null

    /** Starts monitoring once the server's config (its name) can be read. */
    fun install() {
        // A broken config.yml is reported by the core feature; monitoring just stays off then.
        val config = runCatching { surfServerConfig }.getOrNull() ?: return
        CoreMonitoring.install("minestom", config.serverName, config.serverCategory)
    }

    override suspend fun onLoad() {
        MonitoringClient.load()
    }

    override suspend fun onEnable() {
        MonitoringClient.enable { ConnectionManager.onlinePlayers.map { it.uuid } }
        SurfMetrics.serverBasics(maxPlayers = null, plugins = null, pings = { ConnectionManager.onlinePlayers.map { it.latency } })
        SurfMetrics.serverInfo("minestom", MinecraftServer.VERSION_NAME)

        val instances = MinecraftServer.getInstanceManager()
        SurfMetrics.gauge("minestom.instances") { instances.instances.size }
        SurfMetrics.gauge("minestom.chunks.loaded") { instances.instances.sumOf { it.chunks.size } }
        SurfMetrics.gauge("minestom.entities") { instances.instances.sumOf { it.entities.size } }

        val tickTimer = SurfMetrics.timer("minestom.tick", buckets = SurfMetrics.TICK_BUCKETS)
        SurfMetrics.gauge("minestom.tick.last.milliseconds") { lastTickMillis }
        val node = EventNode.all("surf-core-monitoring")
            .addListener(ServerTickMonitorEvent::class.java) { event ->
                val millis = event.tickMonitor.tickTime
                lastTickMillis = millis
                tickTimer.record((millis * 1_000_000).toLong(), TimeUnit.NANOSECONDS)
            }
            .addListener(AsyncPlayerConfigurationEvent::class.java) { event ->
                if (event.isFirstConfig) SurfMetrics.playerLogin("allowed")
            }
            .addListener(ServerListPingEvent::class.java) { SurfMetrics.serverListPinged() }
            .addListener(PlayerCommandEvent::class.java) { SurfMetrics.commandRan("player") }
            .addListener(PlayerDeathEvent::class.java) { SurfMetrics.playerDied() }
        MinecraftServer.getGlobalEventHandler().addChild(node)
        events = node
    }

    override suspend fun onDisable() {
        events?.let { runCatching { MinecraftServer.getGlobalEventHandler().removeChild(it) } }
        events = null
        MonitoringClient.disable()
    }

    override fun onPlayerJoin(player: Player) = SurfMetrics.playerJoined()
    override fun onPlayerQuit(player: Player) = SurfMetrics.playerQuit()
}
