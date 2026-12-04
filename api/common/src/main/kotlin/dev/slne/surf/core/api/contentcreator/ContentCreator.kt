package dev.slne.surf.core.api.contentcreator

import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import java.util.*

public interface ContentCreator {

    /**
     * The UUID of the content creator in minecraft
     */
    public val minecraftUuid: UUID

    /** The account of this content creator on the streaming platform [type], if they have one. */
    public fun getStreamingPlatform(type: PlatformType): StreamingPlatform?
}