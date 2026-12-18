package dev.slne.surf.core.paper.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.client.SurfCoreApiClientImpl
import net.kyori.adventure.util.Services

@AutoService(SurfCoreApi::class)
class SurfCoreApiPaperImpl : SurfCoreApiClientImpl(), Services.Fallback {
    override fun currentServerName() = surfServerConfig.serverName
    override fun currentServerCategory() = surfServerConfig.serverCategory
    override fun currentServerDisplayName() = surfServerConfig.serverDisplayName

    /** `standalone` in `config.yml`, see [isStandaloneServer]. */
    override val isStandalone: Boolean get() = isStandaloneServer
}
