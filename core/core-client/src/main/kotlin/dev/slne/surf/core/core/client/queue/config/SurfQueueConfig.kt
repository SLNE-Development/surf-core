package dev.slne.surf.core.core.client.queue.config

import dev.slne.surf.core.core.client.config.FileConfig
import dev.slne.surf.core.core.client.config.FileConfigs
import java.nio.file.Path
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The queue settings of a game server, in `queue/config.yml` on that server. Read on every transfer
 * tick, so a `/surfcore queue reload` applies at once.
 */
@ConfigSerializable
data class SurfQueueConfig(
    val maxTransfersPerSecond: Int = 20,
) {
    companion object {
        const val FEATURE = "queue"

        /** The key the values had in the config store. */
        private const val SECTION = "server"

        private lateinit var file: FileConfig<SurfQueueConfig>

        /** Loads the config; must be called once, by the platform feature in its load phase. */
        suspend fun init(dataPath: Path) {
            file = FileConfigs.register(FEATURE, dataPath.resolve("config.yml"), SECTION)
        }

        fun getConfig(): SurfQueueConfig = file.value

        /** Reads the file again; `false` when that failed and the previous config stays active. */
        suspend fun reload(): Boolean = file.reload()
    }
}
