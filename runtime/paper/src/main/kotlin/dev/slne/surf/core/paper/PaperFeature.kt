package dev.slne.surf.core.paper

import dev.slne.surf.core.paper.command.PaperAdminAction
import java.nio.file.Path
import kotlin.io.path.createDirectories

/**
 * A feature (former standalone plugin) bundled into [SurfCorePaperPlugin].
 *
 * Lifecycle methods are called by [SurfCorePaperPlugin] in feature order on load/enable
 * and in reverse order on disable.
 */
interface PaperFeature {
    /** Human-readable feature name, also used as the feature's data subfolder. */
    val name: String

    /** Feature-specific data folder inside the shared plugin data folder. */
    val dataPath: Path
        get() = plugin.dataPath.resolve(name).createDirectories()

    /**
     * Whether this feature can be switched on or off per server in `features.yml` (only the
     * features that were separate plugins, installed on some servers only), see
     * [dev.slne.surf.core.core.client.feature.FeatureSwitches].
     */
    val switchable: Boolean
        get() = false

    /** Whether a [switchable] feature is on when `features.yml` does not list it yet. */
    val enabledByDefault: Boolean
        get() = true

    /**
     * Creates and loads every config file of the feature first (so they exist right after
     * startup, not only after a reload), then sets up whatever must exist before enabling.
     */
    suspend fun onLoad() {}
    suspend fun onEnable() {}
    suspend fun onDisable() {}

    /**
     * The actions this feature adds below `/surfcore <name>`. Read once, after every feature was
     * enabled.
     */
    fun adminActions(): List<PaperAdminAction> = emptyList()
}
