package dev.slne.surf.core.paper.monitoring

import com.destroystokyo.paper.event.server.PaperServerListPingEvent
import com.destroystokyo.paper.event.server.ServerTickEndEvent
import dev.slne.surf.core.core.client.monitoring.MonitoringClient
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.core.surfServerConfig
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.monitoring.metrics.SurfMetrics
import io.micrometer.core.instrument.Tags
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerKickEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.server.ServerCommandEvent
import org.bukkit.event.world.ChunkLoadEvent

/**
 * Monitoring on Paper and Folia (docs/monitoring.md): logs to Loki and `/metrics` with players,
 * TPS, tick times, per-world chunks, entities, tile entities and players, server events (logins,
 * kicks, deaths, commands, spawns, chunk loads) and the plugins. [install] runs in the bootstrap
 * phase; the feature (switchable as `monitoring`) applies the config store's tunables and announces
 * the target.
 */
object PaperMonitoringFeature : PaperFeature {
    override val name = CoreMonitoring.FEATURE

    /** How often the worlds are sampled (on the global region, never from the scrape thread). */
    private const val WORLD_SAMPLE_TICKS = 300L

    private class WorldSample(
        @Volatile var chunks: Int = 0,
        @Volatile var entities: Int = 0,
        @Volatile var tileEntities: Int = 0,
        @Volatile var players: Int = 0,
    )

    private val worlds = ConcurrentHashMap<String, WorldSample>()
    private var worldTask: ScheduledTask? = null

    private val TPS_WINDOWS = listOf("1m", "5m", "15m")
    private const val GLOBAL_REGION = "global"
    private val folia by lazy { Bukkit.getServer().isFolia() }
    private val regionTps = RegionTpsSampler()
    private val playerBeats = ConcurrentHashMap<UUID, ScheduledTask>()
    private var globalBeat: ScheduledTask? = null

    private val spawns = SurfMetrics.counterFamily("entity.spawns", "reason")
    private val chunkLoads = SurfMetrics.counterFamily("world.chunk.loads", "kind")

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
        SurfMetrics.serverInfo(if (folia) "folia" else "paper", runCatching { Bukkit.getMinecraftVersion() }.getOrDefault("unknown"))
        SurfMetrics.gauge("paper.view.distance") { Bukkit.getViewDistance() }
        SurfMetrics.gauge("paper.simulation.distance") { Bukkit.getSimulationDistance() }
        SurfMetrics.gauge("worlds.loaded") { Bukkit.getWorlds().size }
        Bukkit.getPluginManager().registerEvents(MetricsListener, plugin)
        if (MonitoringClient.config.worldMetrics) {
            worldTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, { sampleWorlds() }, 20L, WORLD_SAMPLE_TICKS)
        }
        // Plugins enable after surf-core: read the list once the server has started.
        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, {
            SurfMetrics.pluginInfo(Bukkit.getPluginManager().plugins.filter { it.isEnabled }.associate { it.name to it.pluginMeta.version })
        }, 1L)
    }

    override suspend fun onDisable() {
        worldTask?.cancel()
        worldTask = null
        globalBeat?.cancel()
        globalBeat = null
        playerBeats.keys.toList().forEach(::untrackRegion)
        regionTps.forget(GLOBAL_REGION)
        HandlerList.unregisterAll(MetricsListener)
        HandlerList.unregisterAll(TickListener)
        MonitoringClient.disable()
    }

    private object MetricsListener : Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onCommand(event: PlayerCommandPreprocessEvent) {
            SurfMetrics.commandRan("player")
            EssentialsCommandMetrics.commandRan(event.message)
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onConsoleCommand(event: ServerCommandEvent) = SurfMetrics.commandRan("console")

        @EventHandler(priority = EventPriority.MONITOR)
        fun onPreLogin(event: AsyncPlayerPreLoginEvent) = SurfMetrics.playerLogin(
            if (event.loginResult == AsyncPlayerPreLoginEvent.Result.ALLOWED) "allowed" else event.loginResult.name.lowercase(),
        )

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onServerListPing(event: PaperServerListPingEvent) = SurfMetrics.serverListPinged()

        @EventHandler(priority = EventPriority.MONITOR)
        fun onDeath(event: PlayerDeathEvent) = SurfMetrics.playerDied()

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onKick(event: PlayerKickEvent) = SurfMetrics.playerKicked(event.cause.name.lowercase())

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onSpawn(event: CreatureSpawnEvent) = spawns.increment(event.spawnReason.name.lowercase())

        @EventHandler(priority = EventPriority.MONITOR)
        fun onChunkLoad(event: ChunkLoadEvent) = chunkLoads.increment(if (event.isNewChunk) "generated" else "loaded")
    }

    /** Paper only: every tick's duration into `surf_core_paper_tick_seconds` (Folia fires no tick events). */
    private object TickListener : Listener {
        private val tickTimer by lazy { SurfMetrics.timer("paper.tick", buckets = SurfMetrics.TICK_BUCKETS) }

        @EventHandler(priority = EventPriority.MONITOR)
        fun onTickEnd(event: ServerTickEndEvent) =
            tickTimer.record((event.tickDuration * 1_000_000).toLong(), TimeUnit.NANOSECONDS)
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
        SurfMetrics.gauge("folia.tracked.regions") { regionTps.tracked() }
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
        SurfMetrics.gauge("paper.scheduler.pending.tasks") { runCatching { Bukkit.getScheduler().pendingTasks.size }.getOrNull() }
        Bukkit.getPluginManager().registerEvents(TickListener, plugin)
    }

    private fun tickStats(): TickStats? = runCatching { TickStats.of(Bukkit.getServer().tickTimes) }.getOrNull()

    private fun sampleWorlds() {
        for (world in Bukkit.getWorlds()) {
            val sample = worlds.computeIfAbsent(world.name) { name ->
                WorldSample().also { holder ->
                    val tags = Tags.of("world", name)
                    SurfMetrics.gauge("world.chunks.loaded", tags) { holder.chunks }
                    SurfMetrics.gauge("world.entities", tags) { holder.entities }
                    SurfMetrics.gauge("world.tile.entities", tags) { holder.tileEntities }
                    SurfMetrics.gauge("world.players", tags) { holder.players }
                }
            }
            runCatching { sample.chunks = world.chunkCount }
            runCatching { sample.entities = world.entityCount }
            runCatching { sample.tileEntities = world.tileEntityCount }
            runCatching { sample.players = world.playerCount }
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
