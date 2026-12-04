package dev.slne.surf.core.core.client.minimap.config

import org.spongepowered.configurate.ConfigurationNode
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * What the section `journeymap` holds (the former `journeymap.yml`): the JourneyMap settings this server enforces.
 */
@ConfigSerializable
data class JourneyMapConfig(
    @param:Comment("Settings this server enforces on JourneyMap, by JourneyMap's field name (for example caveMapping: NONE). docs/minimap/journeymap-options.md in the surf-core repository lists them all.")
    val options: Map<String, ConfigurationNode> = emptyMap(),
)
