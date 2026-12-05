package dev.slne.surf.core.velocity

import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.core.client.feature.FeatureDescriptor
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import java.nio.file.Path
import kotlin.io.path.createDirectories

/**
 * One feature (core, clan, connection, maintenance, ...) bundled into [SurfCoreVelocityPlugin].
 *
 * The plugin forwards its lifecycle to every feature on proxy initialization: first [onLoad] for
 * all features (before Redis is connected), then [onEnable] for all features, both in registration
 * order; [onDisable] on proxy shutdown in reverse order.
 */
interface VelocityFeature {
    /**
     * Short identifier of the feature; also the name of its subfolder in the plugin's data
     * directory.
     */
    val id: String

    /**
     * The data directory of this feature: `plugins/<plugin id>/<feature id>`.
     */
    val dataDirectory: Path
        get() = plugin.dataPath.resolve(id).createDirectories()

    /**
     * Whether this feature can be switched off per proxy or category in the config store
     * (`/surfcorevelocity config set features <id> false --server <s>`), see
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
     * [player] joined the network: their first server connection after login, to [serverName].
     * Dispatched by the core to every enabled feature in registration order; a failing feature
     * is logged and does not stop the others. Server switches do not call this.
     */
    suspend fun onNetworkJoin(player: Player, serverName: String) {}

    /**
     * [player] left the network after a successful login. Dispatched by the core to every enabled
     * feature in registration order, before the player's session is closed; a failing feature is
     * logged and does not stop the others.
     */
    suspend fun onNetworkQuit(player: Player) {}

    /**
     * The actions this feature adds below `/surfcorevelocity <id>`. Read once, after every
     * feature was enabled.
     */
    fun adminActions(): List<VelocityAdminAction> = emptyList()

    /**
     * Every subtree this feature adds below `/surfcorevelocity`, by name: [adminActions] below
     * [id]. Same contract as on Paper and Minestom, so a feature can add a second subtree.
     */
    fun adminSubtrees(): Map<String, List<VelocityAdminAction>> = mapOf(id to adminActions())
}
