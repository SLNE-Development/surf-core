package dev.slne.surf.core.core.common.clan.config

import dev.slne.surf.api.core.config.SpongeYmlConfigClass
import java.nio.file.Path
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class ClanConfig(
    val whitelistedTags: List<String> = emptyList() // TODO: save in db
) {
    companion object {
        private lateinit var provider: SpongeYmlConfigClass<ClanConfig>

        /**
         * Loads the clan config from the directory [dataPath], writing `config.yml` with the
         * defaults if it does not exist yet. Must run before [getConfig].
         */
        fun init(dataPath: Path) {
            provider = object : SpongeYmlConfigClass<ClanConfig>(
                ClanConfig::class.java,
                dataPath,
                "config.yml"
            ) {}
            provider.init()
        }

        fun getConfig(): ClanConfig = provider.getConfig()

        fun reloadFromFile() {
            provider.reloadFromFile()
        }
    }
}
