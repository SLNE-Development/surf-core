package dev.slne.surf.core.velocity.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.client.SurfCoreApiClientImpl
import net.kyori.adventure.util.Services

@AutoService(SurfCoreApi::class)
class SurfCoreApiVelocityImpl : SurfCoreApiClientImpl(), Services.Fallback {
    override fun getCurrentServerName() = surfServerConfig.serverName
    override fun getCurrentServerCategory() = surfServerConfig.serverCategory
    override fun getCurrentServerDisplayName() = surfServerConfig.serverDisplayName
}
