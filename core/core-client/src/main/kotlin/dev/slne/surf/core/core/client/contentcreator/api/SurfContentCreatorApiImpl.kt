package dev.slne.surf.core.core.client.contentcreator.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.contentcreator.ContentCreator
import dev.slne.surf.core.api.contentcreator.SurfContentCreatorApi
import dev.slne.surf.core.api.contentcreator.listener.StateChangeListener
import dev.slne.surf.core.core.client.contentcreator.LiveTagRenderer
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import java.util.*
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.SurfRegistration

@AutoService(SurfContentCreatorApi::class)
class SurfContentCreatorApiImpl : SurfContentCreatorApi {

    override fun registerStateChangeListener(listener: StateChangeListener): SurfRegistration {
        ContentCreatorService.registerStateChangeListener(listener)
        return SurfRegistration.once { ContentCreatorService.unregisterStateChangeListener(listener) }
    }

    override fun unregisterStateChangeListener(listener: StateChangeListener): Boolean =
        ContentCreatorService.unregisterStateChangeListener(listener)

    override fun contentCreator(playerUuid: UUID): ContentCreator? =
        ContentCreatorService.getContentCreator(playerUuid)

    override fun isLive(playerUuid: UUID): Boolean = LiveTagRenderer.isLive(playerUuid)

    override fun liveTag(playerUuid: UUID, space: Boolean): Component =
        LiveTagRenderer.render(playerUuid, space)
}
