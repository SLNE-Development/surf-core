package dev.slne.surf.core.core.client.essentials.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.essentials.logic.DEFAULT_COUNTDOWN_STEPS
import dev.slne.surf.core.core.client.essentials.logic.DEFAULT_HALVING_ABOVE_SECONDS
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The `/restart` countdown, stored in the config store as feature `essentials`, section `restart`
 * (formerly constants of surf-essentials, so there is no file to migrate). Read on every use, so
 * edits apply to the next announcement. Registered by essentials on Paper and on Minestom, so both
 * announce with the same steps; the proxy's maintenance countdown keeps the defaults of
 * [dev.slne.surf.core.core.client.essentials.logic.countdownThresholds].
 */
@ConfigSerializable
data class RestartConfig(
    @param:Comment("Countdown lengths above this many seconds are announced at every halving down to it.")
    val halvingAboveSeconds: Long = DEFAULT_HALVING_ABOVE_SECONDS,
    @param:Comment("Remaining seconds at which the countdown is announced (below the countdown length).")
    val countdownSteps: List<Long> = DEFAULT_COUNTDOWN_STEPS,
    @param:Comment("Joins are refused during this many last seconds of a countdown (and while shutting down). Paper only.")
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
