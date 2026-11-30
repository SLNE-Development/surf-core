package dev.slne.surf.core.paper.contentcreator

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.core.client.contentcreator.ContentCreatorLifecycle
import dev.slne.surf.core.core.client.contentcreator.config.loadContentCreatorConfig
import dev.slne.surf.core.paper.PaperPlayerFeature
import dev.slne.surf.core.paper.contentcreator.command.contentCreatorAdminActions
import dev.slne.surf.core.paper.contentcreator.listener.PlayerConnectionListener

/**
 * The former surf-content-creator Paper plugin.
 */
object PaperContentCreatorFeature : PaperPlayerFeature {
    override val name = "contentcreator"

    override suspend fun onLoad() {
        loadContentCreatorConfig()
    }

    override suspend fun onEnable() {
        ContentCreatorLifecycle.enable()

        PlayerConnectionListener.register()
    }

    override suspend fun onDisable() {
        ContentCreatorLifecycle.disable()
    }

    override fun adminActions() = contentCreatorAdminActions()
}
