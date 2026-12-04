package dev.slne.surf.core.velocity.monitoring

import com.velocitypowered.api.event.PostOrder
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.command.CommandExecuteEvent
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.LoginEvent
import com.velocitypowered.api.event.player.KickedFromServerEvent
import com.velocitypowered.api.event.player.ServerConnectedEvent
import com.velocitypowered.api.event.proxy.ProxyPingEvent
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.scheduler.ScheduledTask
import dev.slne.surf.core.core.client.monitoring.MonitoringClient
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.core.surfServerConfig
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.monitoring.metrics.ClientBrands
import dev.slne.surf.monitoring.metrics.SurfMetrics
import io.micrometer.core.instrument.Tags
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Monitoring on Velocity (docs/monitoring.md): logs to Loki and `/metrics` with the players of
 * the proxy, players per backend, backend reachability and ping, network joins and quits, server
 * switches, kicks, disconnects, commands and the client versions and brands of the players.
 */
object VelocityMonitoringFeature : VelocityFeature {
    override val id = CoreMonitoring.FEATURE

    /** How often backends are pinged and the client distribution is sampled. */
    private const val SAMPLE_SECONDS = 30L

    private class Backend(@Volatile var up: Int = 0, @Volatile var pingSeconds: Double = Double.NaN)

    private val backends = ConcurrentHashMap<String, Backend>()
    private val clientVersions = SurfMetrics.gaugeFamily("players.client.version", "version")
    private val clientBrands = SurfMetrics.gaugeFamily("players.client.brand", "brand")
    private val disconnects = SurfMetrics.counterFamily("player.disconnects", "status")
    private var sampler: ScheduledTask? = null

    /** Starts monitoring once the proxy's config (its name) is read. */
    fun install() {
        CoreMonitoring.install("velocity", surfServerConfig.serverName, surfServerConfig.serverCategory)
    }

    override suspend fun onLoad() {
        MonitoringClient.load()
    }

    override suspend fun onEnable() {
        val proxy = plugin.proxy
        MonitoringClient.enable { proxy.allPlayers.map { it.uniqueId } }
        proxy.allServers.forEach { trackBackend(it.serverInfo.name) }
        SurfMetrics.serverBasics(
            maxPlayers = { proxy.configuration.showMaxPlayers },
            plugins = { proxy.pluginManager.plugins.size },
            pings = { proxy.allPlayers.map { it.ping } },
        )
        SurfMetrics.serverInfo("velocity", proxy.version.version)
        SurfMetrics.pluginInfo(
            proxy.pluginManager.plugins.associate { it.description.id to it.description.version.orElse("unknown") },
        )
        SurfMetrics.gauge("proxy.backends.registered") { proxy.allServers.size }
        plugin.eventManager.register(plugin, Listener)
        sampler = proxy.scheduler.buildTask(plugin, Runnable { sample() })
            .delay(5, TimeUnit.SECONDS)
            .repeat(SAMPLE_SECONDS, TimeUnit.SECONDS)
            .schedule()
        // Queue lengths come from Redis and look the same everywhere; the backends own the queues
        // (they run the transfers), but only proxies sample them, so a backend adds no series.
        MonitoringClient.startQueueSampler()
    }

    override suspend fun onDisable() {
        sampler?.cancel()
        sampler = null
        runCatching { plugin.eventManager.unregisterListener(plugin, Listener) }
        MonitoringClient.disable()
    }

    override suspend fun onNetworkJoin(player: Player, serverName: String) = SurfMetrics.playerJoined()
    override suspend fun onNetworkQuit(player: Player) = SurfMetrics.playerQuit()

    private fun trackBackend(name: String) {
        if (backends.containsKey(name)) return
        val backend = Backend()
        if (backends.putIfAbsent(name, backend) != null) return
        val tags = Tags.of("backend", name)
        SurfMetrics.gauge("proxy.backend.players", tags) {
            plugin.proxy.getServer(name).map { it.playersConnected.size }.orElse(0)
        }
        SurfMetrics.gauge("proxy.backend.up", tags) { backend.up }
        SurfMetrics.gauge("proxy.backend.ping.seconds", tags) { backend.pingSeconds }
    }

    /** Pings every backend (status ping, like the server list) and counts the clients. */
    private fun sample() {
        val proxy = plugin.proxy
        for (server in proxy.allServers) {
            val name = server.serverInfo.name
            trackBackend(name)
            val backend = backends[name] ?: continue
            val start = System.nanoTime()
            server.ping().orTimeout(5, TimeUnit.SECONDS).whenComplete { _, error ->
                backend.up = if (error == null) 1 else 0
                backend.pingSeconds = if (error == null) (System.nanoTime() - start) / 1_000_000_000.0 else Double.NaN
            }
        }
        val players = proxy.allPlayers
        clientVersions.update(players.groupingBy { it.protocolVersion.versionIntroducedIn }.eachCount())
        clientBrands.update(players.groupingBy { ClientBrands.normalize(it.clientBrand) }.eachCount())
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

        @Subscribe(order = PostOrder.LAST)
        fun onLogin(event: LoginEvent) = SurfMetrics.playerLogin(if (event.result.isAllowed) "allowed" else "denied")

        @Subscribe(order = PostOrder.LAST)
        fun onPing(event: ProxyPingEvent) = SurfMetrics.serverListPinged()

        @Subscribe(order = PostOrder.LAST)
        fun onKicked(event: KickedFromServerEvent) =
            SurfMetrics.counter("proxy.backend.kicks", Tags.of("backend", event.server.serverInfo.name)).increment()

        @Subscribe(order = PostOrder.LAST)
        fun onDisconnect(event: DisconnectEvent) = disconnects.increment(event.loginStatus.name.lowercase())

        @Subscribe(order = PostOrder.LAST)
        fun onCommand(event: CommandExecuteEvent) {
            if (event.result.isAllowed) SurfMetrics.commandRan(if (event.commandSource is Player) "player" else "console")
        }
    }
}
