package dev.slne.surf.core.core.client.contentcreator

import dev.slne.surf.core.core.client.contentcreator.client.ContentClientManager
import dev.slne.surf.core.core.client.contentcreator.platform.ContentCreatorPlatform
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService

/**
 * Starts and stops the platform-neutral part of the content creator plugin.
 */
object ContentCreatorLifecycle {

    /**
     * Connects every configured content client. Creators are cached and watched when they join
     * (the platforms' join hooks), so nothing is fetched here.
     */
    suspend fun enable() {
        ContentClientManager.startAll(ContentCreatorPlatform.pluginScope)
    }

    /**
     * Closes every content client.
     */
    fun disable() {
        ContentClientManager.closeAll()
        ContentCreatorService.clear()
    }
}
