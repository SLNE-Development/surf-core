package dev.slne.surf.core.core.client.minimap.config

import org.spongepowered.configurate.ConfigurationNode
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * What the section `voxelmap` holds (the former `voxelmap.yml`): the VoxelMap settings this server enforces.
 */
@ConfigSerializable
data class VoxelMapConfig(
    @param:Comment("Settings this server enforces on VoxelMap, by VoxelMap's key (for example cavesAllowed: false). docs/minimap/voxelmap-options.md in the surf-core repository lists them all.")
    val options: Map<String, ConfigurationNode> = emptyMap(),
)
