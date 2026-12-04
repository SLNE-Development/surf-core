package dev.slne.surf.core.api.contentcreator

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.contentcreator.listener.StateChangeListener
import java.util.*
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.SurfRegistration

private val instance = requiredFeatureService<SurfContentCreatorApi>("contentcreator")

interface SurfContentCreatorApi {

    /**
     * Registers [listener] for live state changes of content creators on this server.
     *
     * @return the handle that removes it again (same as [unregisterStateChangeListener])
     */
    fun registerStateChangeListener(listener: StateChangeListener): SurfRegistration

    /**
     * Removes a listener added with [registerStateChangeListener], e.g. when the registering plugin
     * is disabled, so it (and its class loader) is not kept.
     *
     * @return whether [listener] was registered
     */
    fun unregisterStateChangeListener(listener: StateChangeListener): Boolean

    /**
     * Returns the content creator behind [playerUuid], or `null` if that player is not on this
     * server or has no linked streaming platform.
     */
    fun contentCreator(playerUuid: UUID): ContentCreator?

    /**
     * Whether the content creator behind [playerUuid] is currently live on any platform.
     */
    fun isLive(playerUuid: UUID): Boolean

    /**
     * Renders the live tag of [playerUuid], or an empty component if that player is not live.
     *
     * @param space whether the tag is prefixed with a space
     */
    fun liveTag(playerUuid: UUID, space: Boolean): Component

    /** [liveTag] prefixed with a space. */
    fun liveTag(playerUuid: UUID): Component = liveTag(playerUuid, true)

    companion object : SurfContentCreatorApi by instance {
        val INSTANCE: SurfContentCreatorApi get() = instance
    }
}
