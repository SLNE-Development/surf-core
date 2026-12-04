package dev.slne.surf.core.core.client

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.feature.FeatureDescriptor
import dev.slne.surf.core.core.client.feature.FeatureSwitches
import dev.slne.surf.core.core.common.config.ConfigIdentity
import java.nio.file.Path
import kotlinx.coroutines.CancellationException

/**
 * The start sequence every surf-core plugin (Paper, Velocity, Minestom) runs against the shared
 * libraries, kept in one place because its order is a contract:
 *
 * 1. [SurfCoreClient.load] creates the connections and registers the core's own Redis structures,
 * 2. [SurfCoreClient.connectRabbit],
 * 3. [ConfigStore.start] (the identity is read only now, after `load`),
 * 4. [FeatureSwitches.load] decides which features run here; it needs the config store,
 * 5. the platform loads those features; they register their Redis structures here, because
 * 6. [SurfCoreClient.connectRedis] freezes surf-redis (`createSyncStructure` requires `!isFrozen()`).
 *
 * What happens after Redis (registering the server, enabling features, `SurfCoreClient.start`) is
 * deliberately left to the platforms: Paper and Minestom register their server while loading,
 * Velocity in the core feature's `onEnable`, and Paper starts the client from its core feature.
 *
 * @param F the platform's feature type
 */
class ClientStartup<F>(
    private val dataPath: Path,
    private val identity: () -> ConfigIdentity,
    private val descriptor: (F) -> FeatureDescriptor,
    private val steps: Steps = Steps.Live,
) {
    /**
     * Runs the sequence for [allFeatures] and returns the features that run here, as
     * [loadFeatures] returned them, or `null` if [loadFeatures] aborted the start (Velocity, when a
     * critical feature failed and the proxy is shutting down): Redis is then not connected.
     *
     * A failing Redis connection is rethrown as [RedisConnectFailure], so a platform can tell it
     * apart from a failing feature.
     */
    suspend fun load(allFeatures: List<F>, loadFeatures: suspend (enabled: List<F>) -> List<F>?): List<F>? {
        steps.loadClient(dataPath)
        steps.connectRabbit()
        steps.startConfigStore(identity(), dataPath)

        val enabledNames = steps.decideFeatures(allFeatures.map(descriptor), dataPath).toSet()
        val enabled = allFeatures.filter { descriptor(it).name in enabledNames }

        val loaded = loadFeatures(enabled) ?: return null

        try {
            steps.connectRedis()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw RedisConnectFailure(e)
        }
        return loaded
    }

    /** Redis could not be connected after the features were loaded. */
    class RedisConnectFailure(cause: Exception) : IllegalStateException("Redis could not be connected", cause)

    /** The library calls of the sequence; replaced in tests. */
    interface Steps {
        fun loadClient(dataPath: Path)
        suspend fun connectRabbit()
        suspend fun startConfigStore(identity: ConfigIdentity, dataPath: Path)

        /** The names of the features to run, see [FeatureSwitches.load]. */
        suspend fun decideFeatures(features: List<FeatureDescriptor>, dataPath: Path): List<String>
        suspend fun connectRedis()

        object Live : Steps {
            override fun loadClient(dataPath: Path) = SurfCoreClient.load(dataPath)
            override suspend fun connectRabbit() = SurfCoreClient.connectRabbit()
            override suspend fun startConfigStore(identity: ConfigIdentity, dataPath: Path) =
                ConfigStore.start(identity, dataPath)

            override suspend fun decideFeatures(features: List<FeatureDescriptor>, dataPath: Path) =
                FeatureSwitches.load(features, dataPath).enabled

            override suspend fun connectRedis() = SurfCoreClient.connectRedis()
        }
    }
}
