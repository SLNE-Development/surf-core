package dev.slne.surf.core.core.client.minimap.config

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.minimap.platform.MinimapPlatform
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration
import kotlin.time.TimeSource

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
     * The config store could not be reached; every section keeps the config it had before.
     */
    data class Failed(override val duration: Duration) : ReloadResult
}

/**
 * The companion's config, stored in the config store as feature `minimap` with one section per former file:
 * `config` (every map mod, former `config.yml`), `xaero` (`xaero.yml`), `journeymap` (`journeymap.yml`) and
 * `voxelmap` (`voxelmap.yml`). The former files are migrated once. Per-server mod rules are set with
 * `/surfcore config set minimap <path> <value> --server <s>`.
 *
 * Edits reach every server at runtime: [current] is rebuilt and the [onChange] listeners (the platforms, which
 * sync every player again) are called.
 */
object CompanionConfigs {
    const val FEATURE = "minimap"

    private val log = logger()
    private val listeners = CopyOnWriteArrayList<(CompanionSettings) -> Unit>()

    private lateinit var main: StoredConfig<MinimapCompanionConfig>
    private lateinit var xaero: StoredConfig<XaeroConfig>
    private lateinit var journeyMap: StoredConfig<JourneyMapConfig>
    private lateinit var voxelMap: StoredConfig<VoxelMapConfig>

    @Volatile
    private var settings: CompanionSettings? = null

    /**
     * The settings every sync reads: all four sections as they were last loaded together.
     */
    val current: CompanionSettings
        get() = settings ?: error("The companion's config is not loaded yet")

    /**
     * Registers the four sections in the config store and checks the global settings and the options of the map
     * mods, so their warnings and the options the global settings override show up at startup.
     */
    suspend fun init(dataPath: Path = MinimapPlatform.dataPath) {
        main = ConfigStore.register(FEATURE, "config", dataPath.resolve("config.yml"))
        xaero = ConfigStore.register(FEATURE, "xaero", dataPath.resolve("xaero.yml"))
        journeyMap = ConfigStore.register(FEATURE, "journeymap", dataPath.resolve("journeymap.yml"))
        voxelMap = ConfigStore.register(FEATURE, "voxelmap", dataPath.resolve("voxelmap.yml"))
        settings = snapshot()

        for (stored in listOf(main, xaero, journeyMap, voxelMap)) {
            stored.onChange { changed() }
        }
    }

    /**
     * Calls [listener] with the new settings whenever an admin edits the config anywhere in the network.
     */
    fun onChange(listener: (CompanionSettings) -> Unit) {
        listeners += listener
    }

    /**
     * Loads the config of the feature from the config store again. Changed sections become [current] (and are
     * checked, which logs their warnings) and reach the [onChange] listeners; the caller syncs every player again
     * anyway. When the microservice cannot be reached the result is [ReloadResult.Failed] and nothing changes.
     */
    suspend fun reload(): ReloadResult {
        val start = TimeSource.Monotonic.markNow()
        if (!ConfigStore.reloadFeature(FEATURE)) {
            return ReloadResult.Failed(start.elapsedNow())
        }
        return ReloadResult.Reloaded(current, start.elapsedNow())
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
