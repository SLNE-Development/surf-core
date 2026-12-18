package dev.slne.surf.core.api.contentcreator

import java.util.*
import net.kyori.adventure.text.Component

/** The content creator state of a single player. See [SurfContentCreatorApi]. */
public interface ContentCreatorCapability {
    public val uuid: UUID

    /**
     * This player as a content creator, or `null` if they have no linked streaming platform or are
     * not on this server (creators are only loaded where they are online).
     */
    public fun contentCreator(): ContentCreator? = SurfContentCreatorApi.contentCreator(uuid)

    /** Whether this player is currently live on any platform. */
    public val isLive: Boolean get() = SurfContentCreatorApi.isLive(uuid)

    /** The live tag of this player, or an empty component if they are not live. */
    public fun liveTag(space: Boolean = true): Component = SurfContentCreatorApi.liveTag(uuid, space)
}
