package dev.slne.surf.core.paper.essentials

import dev.slne.surf.api.paper.SurfApiPaper
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.extensions.pluginManager
import dev.slne.surf.api.paper.packet.SurfPaperPacketApi
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.essentials.command.essentialsAdminActions
import dev.slne.surf.core.paper.essentials.config.RestartConfigFile
import dev.slne.surf.core.paper.essentials.handler.SignVisualHandler
import dev.slne.surf.core.api.feature.SurfFeatures
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.paper.essentials.listener.CanvasListener
import dev.slne.surf.core.paper.essentials.listener.RestartRequirement
import dev.slne.surf.core.paper.essentials.service.SignService
import dev.slne.surf.core.paper.monitoring.EssentialsCommandMetrics
import dev.slne.surf.core.paper.plugin

/**
 * The former surf-essentials Paper plugin. Its void world generator is now the default world
 * generator of [dev.slne.surf.core.paper.SurfCorePaperPlugin].
 */
object PaperEssentialsFeature : PaperFeature {
    override val name = "essentials"
    override val switchable = true

    override suspend fun onLoad() {
        RestartConfigFile.init()
    }

    override suspend fun onEnable() {
        EssentialsCommandMetrics.track { PaperCommandManager.registerAll() }
        PaperListenerManager.registerAll()
        SurfPaperPacketApi.registerPacketLoreListener(
            plugin,
            SignService.keySignedBy,
            SignVisualHandler
        )

        if (SurfApiPaper.isCanvasMc) {
            CanvasListener.register()
        }

        if (SurfFeatures.isEnabled(JoinRequirements.FEATURE)) {
            JoinRequirements.register(RestartRequirement.ID, RestartRequirement)
        }
    }

    override suspend fun onDisable() {
        JoinRequirements.unregister(RestartRequirement.ID)
    }

    override fun adminActions() = essentialsAdminActions()

    fun isSurvivalServer()= pluginManager.isPluginEnabled("surf-freebuild-paper")
}
