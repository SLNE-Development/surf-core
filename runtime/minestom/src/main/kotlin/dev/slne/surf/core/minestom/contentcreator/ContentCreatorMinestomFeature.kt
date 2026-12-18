package dev.slne.surf.core.minestom.contentcreator

import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.core.core.client.contentcreator.ContentCreatorLifecycle
import dev.slne.surf.core.core.client.contentcreator.client.ContentClientManager
import dev.slne.surf.core.core.client.contentcreator.config.loadContentCreatorConfig
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.command.contentCreatorAdminActions
import kotlinx.coroutines.launch
import net.minestom.server.entity.Player

/**
 * The former surf-content-creator Minestom plugin.
 */
object ContentCreatorMinestomFeature : MinestomFeature {
    override val id = "contentcreator"

    override suspend fun onLoad() {
        loadContentCreatorConfig()
    }

    /** The stream clients start once Redis is connected, as on Paper. */
    override suspend fun onEnable() {
        ContentCreatorLifecycle.enable()
    }

    override fun adminActions() = contentCreatorAdminActions()

    override suspend fun onDisable() {
        ContentCreatorLifecycle.disable()
    }

    override fun onPlayerJoin(player: Player) {
        val playerUuid = player.uuid

        ContentCreatorService.beginSession(playerUuid)

        minestomAsyncScope.launch {
            ContentCreatorService.cacheCreator(playerUuid)
            ContentClientManager.enableStreamEventListener(playerUuid)
        }
    }

    override fun onPlayerQuit(player: Player) {
        val creator = ContentCreatorService.endSession(player.uuid) ?: return

        minestomAsyncScope.launch {
            ContentClientManager.disableStreamEventListener(creator)
        }
    }
}
