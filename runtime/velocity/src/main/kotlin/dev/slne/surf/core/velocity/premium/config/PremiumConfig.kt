package dev.slne.surf.core.velocity.premium.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The premium config, stored in the config store as feature `premium` (formerly constants of
 * surf-premium, so there is no file to migrate). Read on every use, so edits apply at runtime.
 */
@ConfigSerializable
data class PremiumConfig(
    @param:Comment("Shop link shown by /premium.")
    val shopUrl: String = "https://server.castcrafter.de/shop",
    @param:Comment("LuckPerms group that grants the premium benefits.")
    val premiumGroup: String = "premium",
    @param:Comment("LuckPerms group that grants the priority queue.")
    val priorityGroup: String = "priority",
    @param:Comment("LuckPerms action source (or the part after '@') of Tebex purchases.")
    val tebexSource: String = "tebex",
)

object PremiumConfigFile {
    lateinit var stored: StoredConfig<PremiumConfig>
        private set

    suspend fun init() {
        stored = ConfigStore.register("premium")
    }
}

val premiumConfig: PremiumConfig get() = PremiumConfigFile.stored.value
