package dev.slne.surf.core.core.client.minimap.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.minimap.SurfMinimapApi
import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
import dev.slne.surf.core.core.client.minimap.platform.MinimapPlatform
import dev.slne.surf.core.core.client.minimap.world.LevelIds
import dev.slne.surf.core.core.client.minimap.xaero.XaeroSyncService
import java.util.*
import net.kyori.adventure.key.Key
import net.kyori.adventure.util.Services

@AutoService(SurfMinimapApi::class)
class SurfMinimapApiImpl : SurfMinimapApi, Services.Fallback {
    override fun levelId(worldKey: Key): Int? =
        MinimapPlatform.worldIdentity(worldKey)?.let { identity ->
            LevelIds.resolve(worldKey, identity, CompanionConfigs.current.config)
        }

    override fun minimapLevelId(playerUuid: UUID): Int? = XaeroSyncService.lastSentLevelId(playerUuid)
}
