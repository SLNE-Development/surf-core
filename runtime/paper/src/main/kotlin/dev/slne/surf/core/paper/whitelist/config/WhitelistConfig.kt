package dev.slne.surf.core.paper.whitelist.config

import dev.slne.surf.api.core.config.SpongeYmlConfigClass
import dev.slne.surf.core.paper.whitelist.PaperWhitelistFeature
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class WhitelistConfig(
    var whitelistEnabled: Boolean = true
) {
    companion object : SpongeYmlConfigClass<WhitelistConfig>(
        WhitelistConfig::class.java,
        PaperWhitelistFeature.dataPath,
        "config.yml"
    )
}
