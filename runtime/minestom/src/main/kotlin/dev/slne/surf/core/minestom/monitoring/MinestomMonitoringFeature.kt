package dev.slne.surf.core.minestom.monitoring

import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.core.client.monitoring.MonitoringClient
import dev.slne.surf.core.core.common.monitoring.SurfMetrics
import dev.slne.surf.core.core.common.monitoring.SurfMonitoring
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.core.surfServerConfig
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.event.EventListener
import net.minestom.server.event.server.ServerTickMonitorEvent

/**
 * Monitoring on Minestom (docs/monitoring.md): logs to Loki and `/metrics` with players and the
 * tick time (`surf_core_minestom_tick_seconds`, last tick in milliseconds as a gauge).
 */
object MinestomMonitoringFeature : MinestomFeature {
    override val id = SurfMonitoring.FEATURE

    @Volatile
    private var lastTickMillis = Double.NaN
    private var tickListener: EventListener<ServerTickMonitorEvent>? = null

    /** Starts monitoring once the server's config (its name) can be read. */
    fun install() {
        // A broken config.yml is reported by the core feature; monitoring just stays off then.
        val config = runCatching { surfServerConfig }.getOrNull() ?: return
        SurfMonitoring.install("minestom", config.serverName, config.serverCategory)
    }

    override suspend fun onLoad() {
        MonitoringClient.load()
    }

    override suspend fun onEnable() {
        MonitoringClient.enable { ConnectionManager.onlinePlayers.map { it.uuid } }

        val tickTimer = SurfMetrics.timer("minestom.tick")
        SurfMetrics.gauge("minestom.tick.last.milliseconds") { lastTickMillis }
        val listener = EventListener.of(ServerTickMonitorEvent::class.java) { event ->
            val millis = event.tickMonitor.tickTime
            lastTickMillis = millis
            tickTimer.record((millis * 1_000_000).toLong(), TimeUnit.NANOSECONDS)
        }
        MinecraftServer.getGlobalEventHandler().addListener(listener)
        tickListener = listener
    }

    override suspend fun onDisable() {
        tickListener?.let { runCatching { MinecraftServer.getGlobalEventHandler().removeListener(it) } }
        tickListener = null
        MonitoringClient.disable()
    }

    override fun onPlayerJoin(player: Player) = SurfMetrics.playerJoined()
    override fun onPlayerQuit(player: Player) = SurfMetrics.playerQuit()
}
