package dev.slne.surf.core.core.client.minimap.config

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.config.FileConfig
import dev.slne.surf.core.core.client.config.FileConfigs
import dev.slne.surf.core.core.client.minimap.platform.MinimapPlatform
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The outcome of [CompanionConfigs.reload].
 */
sealed interface ReloadResult {
    val duration: Duration

    data class Reloaded(val settings: CompanionSettings, override val duration: Duration) : ReloadResult {
        val config get() = settings.config
        val globalSettings get() = settings.global
        val xaero get() = settings.xaero
        val profile get() = settings.xaeroProfile
        val journeyMap get() = settings.journeyMap
        val journeyMapProfile get() = settings.journeyMapProfile
        val voxelMap get() = settings.voxelMap
        val voxelMapProfile get() = settings.voxelMapProfile
    }

    /**
     * A file could not be loaded (see the console); every section keeps the config it had before.
     */
    data class Failed(override val duration: Duration) : ReloadResult
}

/**
 * The companion's config, in four files in the `minimap` folder of each server: `config.yml` (every map mod),
 * `xaero.yml`, `journeymap.yml` and `voxelmap.yml`.
 *
 * Edits apply with `/surfcore minimap reload`: [current] is rebuilt and the [onChange] listeners (the platforms,
 * which sync every player again) are called.
 */
object CompanionConfigs {
    const val FEATURE = "minimap"

    private val log = logger()
    private val listeners = CopyOnWriteArrayList<(CompanionSettings) -> Unit>()

    private lateinit var main: FileConfig<MinimapCompanionConfig>
    private lateinit var xaero: FileConfig<XaeroConfig>
    private lateinit var journeyMap: FileConfig<JourneyMapConfig>
    private lateinit var voxelMap: FileConfig<VoxelMapConfig>

    private val files get() = listOf(main, xaero, journeyMap, voxelMap)

    /** Set while [reload] loads the files one by one, so the listeners are called once for all four. */
    @Volatile
    private var reloading = false
    private val reloadLock = Mutex()

    @Volatile
    private var settings: CompanionSettings? = null

    /**
     * The settings every sync reads: all four sections as they were last loaded together.
     */
    val current: CompanionSettings
        get() = settings ?: error("The companion's config is not loaded yet")

    /**
     * Loads the four files and checks the global settings and the options of the map mods, so their warnings and
     * the options the global settings override show up at startup.
     */
    suspend fun init(dataPath: Path = MinimapPlatform.dataPath) {
        main = FileConfigs.register(FEATURE, dataPath.resolve("config.yml"), "config")
        xaero = FileConfigs.register(FEATURE, dataPath.resolve("xaero.yml"), "xaero")
        journeyMap = FileConfigs.register(FEATURE, dataPath.resolve("journeymap.yml"), "journeymap")
        voxelMap = FileConfigs.register(FEATURE, dataPath.resolve("voxelmap.yml"), "voxelmap")
        settings = snapshot()

        for (file in files) {
            file.onChange { if (!reloading) changed() }
        }
    }

    /**
     * Calls [listener] with the new settings whenever the files were loaded again.
     */
    fun onChange(listener: (CompanionSettings) -> Unit) {
        listeners += listener
    }

    /**
     * Loads the four files again. They become [current] together (and are checked, which logs their warnings) and
     * reach the [onChange] listeners; the caller syncs every player again anyway. When one of them cannot be
     * loaded the result is [ReloadResult.Failed] and [current] stays as it is.
     */
    suspend fun reload(): ReloadResult = reloadLock.withLock {
        val start = TimeSource.Monotonic.markNow()
        reloading = true
        val loaded = try {
            files.map { it.reload() }.all { it }
        } finally {
            reloading = false
        }
        if (!loaded) return@withLock ReloadResult.Failed(start.elapsedNow())
        changed()
        ReloadResult.Reloaded(current, start.elapsedNow())
    }

    @Synchronized
    private fun refresh(): CompanionSettings = snapshot().also { settings = it }

    private fun snapshot() = CompanionSettings(main.value, xaero.value, journeyMap.value, voxelMap.value)

    private fun changed() {
        val loaded = refresh()
        for (listener in listeners) {
            try {
                listener(loaded)
            } catch (e: Exception) {
                log.atSevere().withCause(e).log("Minimap config listener failed")
            }
        }
    }
}
