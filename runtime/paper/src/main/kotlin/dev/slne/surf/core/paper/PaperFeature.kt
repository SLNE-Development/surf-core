package dev.slne.surf.core.paper

import dev.slne.surf.core.core.client.feature.FeatureDescriptor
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
     * Whether this feature can be switched off per server or category in the config store
     * (`/surfcore config set features <name> false --server <s>`), see
     * [dev.slne.surf.core.core.client.feature.FeatureSwitches]. Only the core cannot.
     */
    val switchable: Boolean
        get() = true

    /** Whether a [switchable] feature is on when no switch in the store says otherwise. */
    val enabledByDefault: Boolean
        get() = true

    val descriptor: FeatureDescriptor
        get() = FeatureDescriptor(name, switchable, enabledByDefault)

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
