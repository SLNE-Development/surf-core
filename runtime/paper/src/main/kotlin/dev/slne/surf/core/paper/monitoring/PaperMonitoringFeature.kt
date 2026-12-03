package dev.slne.surf.core.paper.monitoring

import dev.slne.surf.core.core.client.monitoring.MonitoringClient
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.monitoring.metrics.SurfMetrics
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.core.surfServerConfig
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import dev.slne.surf.core.paper.plugin
import io.micrometer.core.instrument.Tags
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import com.destroystokyo.paper.event.server.PaperServerListPingEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * Monitoring on Paper (docs/monitoring.md): logs to Loki and `/metrics` with players, TPS, MSPT
 * and per-world chunks, entities and players. [install] runs in the bootstrap phase; the feature
 * (switchable as `monitoring`) applies the config store's tunables and announces the target.
 */
object PaperMonitoringFeature : PaperFeature {
    override val name = CoreMonitoring.FEATURE

    /** How often the worlds are sampled (on the global region, never from the scrape thread). */
    private const val WORLD_SAMPLE_TICKS = 300L

    private class WorldSample(@Volatile var chunks: Int = 0, @Volatile var entities: Int = 0, @Volatile var players: Int = 0)

    private val worlds = ConcurrentHashMap<String, WorldSample>()
    private var worldTask: ScheduledTask? = null

    private val TPS_WINDOWS = listOf("1m", "5m", "15m")
    private const val GLOBAL_REGION = "global"
    private val folia by lazy { Bukkit.getServer().isFolia() }
    private val regionTps = RegionTpsSampler()
    private val playerBeats = ConcurrentHashMap<UUID, ScheduledTask>()
    private var globalBeat: ScheduledTask? = null

    /** Starts monitoring right after the core bootstrap read the server's name. */
    fun install() {
        CoreMonitoring.install("paper", surfServerConfig.serverName, surfServerConfig.serverCategory)
    }

    override suspend fun onLoad() {
        MonitoringClient.load()
    }

    override suspend fun onEnable() {
        MonitoringClient.enable { Bukkit.getOnlinePlayers().map { it.uniqueId } }
        registerPerformance()
        SurfMetrics.serverBasics(
            maxPlayers = { Bukkit.getMaxPlayers() },
            plugins = { Bukkit.getPluginManager().plugins.count { it.isEnabled } },
            pings = { Bukkit.getOnlinePlayers().map { it.ping } },
        )
        Bukkit.getPluginManager().registerEvents(MetricsListener, plugin)
        if (MonitoringClient.config.worldMetrics) {
            worldTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, { sampleWorlds() }, 20L, WORLD_SAMPLE_TICKS)
        }
    }

    override suspend fun onDisable() {
        worldTask?.cancel()
        worldTask = null
        globalBeat?.cancel()
        globalBeat = null
        playerBeats.keys.toList().forEach(::untrackRegion)
        regionTps.forget(GLOBAL_REGION)
        HandlerList.unregisterAll(MetricsListener)
        MonitoringClient.disable()
    }

    private object MetricsListener : Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onCommand(event: PlayerCommandPreprocessEvent) = EssentialsCommandMetrics.commandRan(event.message)

        @EventHandler(priority = EventPriority.MONITOR)
        fun onPreLogin(event: AsyncPlayerPreLoginEvent) = SurfMetrics.playerLogin(
            if (event.loginResult == AsyncPlayerPreLoginEvent.Result.ALLOWED) "allowed" else event.loginResult.name.lowercase(),
        )

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onServerListPing(event: PaperServerListPingEvent) = SurfMetrics.serverListPinged()

        @EventHandler(priority = EventPriority.MONITOR)
        fun onDeath(event: PlayerDeathEvent) = SurfMetrics.counter("player.deaths").increment()
    }

    override fun onPlayerJoin(event: PlayerJoinEvent) {
        SurfMetrics.playerJoined()
        if (globalBeat != null) trackRegion(event.player)
    }

    override fun onPlayerQuit(event: PlayerQuitEvent) {
        SurfMetrics.playerQuit()
        untrackRegion(event.player.uniqueId)
    }

    private fun registerPerformance() {
        if (folia) registerRegionTps() else registerServerTps()
    }

    /** Folia: TPS of the slowest region, no MSPT (the API exposes no region tick times). */
    private fun registerRegionTps() {
        TPS_WINDOWS.forEachIndexed { index, window ->
            SurfMetrics.gauge("paper.tps", Tags.of("window", window)) { regionTps.average(index) }
        }
        SurfMetrics.gauge("paper.tps", Tags.of("window", "now")) { regionTps.lowest() }
        SurfMetrics.gauge("paper.folia") { 1 }
        var lastSample = System.nanoTime()
        globalBeat = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, {
            regionTps.beat(GLOBAL_REGION)
            val now = System.nanoTime()
            regionTps.sample((now - lastSample) / 1_000_000_000.0)
            lastSample = now
        }, RegionTpsSampler.BEAT_TICKS, RegionTpsSampler.BEAT_TICKS)
        Bukkit.getOnlinePlayers().forEach(::trackRegion)
    }

    /** Beats on the player's own region for as long as the player is on this server. */
    private fun trackRegion(player: Player) {
        val id = player.uniqueId
        player.scheduler.runAtFixedRate(
            plugin,
            { regionTps.beat(id) },
            { regionTps.forget(id) },
            RegionTpsSampler.BEAT_TICKS,
            RegionTpsSampler.BEAT_TICKS,
        )?.let { playerBeats.put(id, it)?.cancel() }
    }

    private fun untrackRegion(id: UUID) {
        playerBeats.remove(id)?.cancel()
        regionTps.forget(id)
    }

    private fun registerServerTps() {
        TPS_WINDOWS.forEachIndexed { index, window ->
            SurfMetrics.gauge("paper.tps", Tags.of("window", window)) {
                runCatching { Bukkit.getTPS()[index].coerceAtMost(20.0) }.getOrNull()
            }
        }
        SurfMetrics.gauge("paper.mspt", Tags.of("stat", "avg")) { tickStats()?.average }
        SurfMetrics.gauge("paper.mspt", Tags.of("stat", "p95")) { tickStats()?.p95 }
        SurfMetrics.gauge("paper.mspt", Tags.of("stat", "max")) { tickStats()?.max }
    }

    private fun tickStats(): TickStats? = runCatching { TickStats.of(Bukkit.getServer().tickTimes) }.getOrNull()

    private fun sampleWorlds() {
        for (world in Bukkit.getWorlds()) {
            val sample = worlds.computeIfAbsent(world.name) { name ->
                WorldSample().also { holder ->
                    val tags = Tags.of("world", name)
                    SurfMetrics.gauge("world.chunks.loaded", tags) { holder.chunks }
                    SurfMetrics.gauge("world.entities", tags) { holder.entities }
                    SurfMetrics.gauge("world.players", tags) { holder.players }
                }
            }
            runCatching {
                sample.chunks = world.chunkCount
                sample.entities = world.entityCount
                sample.players = world.playerCount
            }
        }
    }
}

/** Average, 95th percentile and maximum of tick durations, in milliseconds. */
data class TickStats(val average: Double, val p95: Double, val max: Double) {
    companion object {
        /** From Paper's tick times (nanoseconds of the last 100 ticks); `null` without ticks. */
        fun of(tickNanos: LongArray): TickStats? {
            val ticks = tickNanos.filter { it > 0 }.sorted()
            if (ticks.isEmpty()) return null
            val p95Index = ((ticks.size - 1) * 0.95).toInt()
            return TickStats(ticks.average() / 1_000_000.0, ticks[p95Index] / 1_000_000.0, ticks.last() / 1_000_000.0)
        }
    }
}
