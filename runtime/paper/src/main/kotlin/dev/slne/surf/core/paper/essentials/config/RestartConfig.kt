package dev.slne.surf.core.paper.essentials.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The `/restart` countdown, stored in the config store as feature `essentials`, section `restart`
 * (formerly constants of surf-essentials, so there is no file to migrate). Read on every use, so
 * edits apply to the next announcement.
 */
@ConfigSerializable
data class RestartConfig(
    @param:Comment("Countdown lengths above this many seconds are announced at every halving down to it.")
    val halvingAboveSeconds: Long = 600,
    @param:Comment("Remaining seconds at which the countdown is announced (below the countdown length).")
    val countdownSteps: List<Long> = listOf(300, 180, 120, 60, 30, 15, 10, 5, 3, 2, 1),
    @param:Comment("Joins are refused during this many last seconds of a countdown (and while shutting down).")
    val joinBlockSeconds: Long = 30,
)

object RestartConfigFile {
    lateinit var stored: StoredConfig<RestartConfig>
        private set

    suspend fun init() {
        stored = ConfigStore.register("essentials", section = "restart")
    }
}

val restartConfig: RestartConfig get() = RestartConfigFile.stored.value
