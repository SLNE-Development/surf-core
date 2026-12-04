package dev.slne.surf.core.minestom.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.client.SurfCoreApiClientImpl
import net.kyori.adventure.util.Services

@AutoService(SurfCoreApi::class)
class SurfCoreApiMinestomImpl : SurfCoreApiClientImpl(), Services.Fallback {
    override fun currentServerName() = surfServerConfig.serverName
    override fun currentServerCategory() = surfServerConfig.serverCategory
    override fun currentServerDisplayName() = surfServerConfig.serverDisplayName
}
