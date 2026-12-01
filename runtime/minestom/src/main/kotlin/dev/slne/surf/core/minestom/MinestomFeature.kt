package dev.slne.surf.core.minestom

import dev.slne.surf.core.core.client.feature.FeatureDescriptor
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import java.nio.file.Path
import kotlin.io.path.createDirectories
import net.minestom.server.entity.Player

/**
 * One feature (chat, friends, clan, tab, ...) bundled into [SurfCoreMinestomPlugin].
 *
 * The plugin forwards its own lifecycle to every feature: [onLoad] and [onEnable] in the order the
 * features are registered, [onDisable] in reverse order. The core's
 * [dev.slne.surf.core.minestom.player.MinestomPlayerConnectListener] forwards the players joining
 * and leaving ([onPlayerJoin], [onPlayerQuit]) in registration order, after it handled them itself.
 */
interface MinestomFeature {
    /**
     * Short identifier of the feature; also the name of its subfolder in the plugin's data
     * directory.
     */
    val id: String

    /**
     * The data directory of this feature: `plugins/<plugin id>/<feature id>`. Each feature gets its
     * own subfolder since several of them use the same file names (e.g. `config.yml`).
     */
    val dataDirectory: Path
        get() = SurfCoreMinestomPlugin.dataDirectory.resolve(id).createDirectories()

    /**
     * Whether this feature can be switched off per server or category in the config store
     * (`/surfcore config set features <id> false --server <s>`), see
     * [dev.slne.surf.core.core.client.feature.FeatureSwitches]. Only the core cannot.
     */
    val switchable: Boolean
        get() = true

    /** Whether a [switchable] feature is on when no switch in the store says otherwise. */
    val enabledByDefault: Boolean
        get() = true

    val descriptor: FeatureDescriptor
        get() = FeatureDescriptor(id, switchable, enabledByDefault)

    /**
     * Creates and loads every config file of the feature first (so they exist right after
     * startup, not only after a reload), then sets up whatever must exist before enabling.
     */
    suspend fun onLoad() = Unit

    suspend fun onEnable() = Unit

    suspend fun onDisable() = Unit

    /**
     * Called when [player] has spawned on this server for the first time; their network session
     * was verified while they were configured.
     */
    fun onPlayerJoin(player: Player) = Unit

    /**
     * Called when [player] disconnects from this server.
     */
    fun onPlayerQuit(player: Player) = Unit

    /**
     * The actions this feature adds below `/surfcore <id>`. Read once, after every feature was
     * enabled.
     */
    fun adminActions(): List<MinestomAdminAction> = emptyList()

    /**
     * Every subtree this feature adds below `/surfcore`, by name: [adminActions] below [id]. The
     * core overrides it to add `/surfcore network` as well.
     */
    fun adminSubtrees(): Map<String, List<MinestomAdminAction>> = mapOf(id to adminActions())
}
