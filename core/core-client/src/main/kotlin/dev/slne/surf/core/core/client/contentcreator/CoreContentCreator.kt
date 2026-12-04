package dev.slne.surf.core.core.client.contentcreator

import dev.slne.surf.core.api.contentcreator.ContentCreator
import dev.slne.surf.core.api.contentcreator.StreamingPlatform
import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import dev.slne.surf.core.api.contentcreator.toStreamingPlatform
import java.util.*

data class CoreContentCreator(
    override val minecraftUuid: UUID,
) : ContentCreator {

    @Volatile
    private var twitchPlatform: StreamingPlatform? = null

    @Volatile
    var twitchName: String? = null
        set(value) {
            twitchPlatform = value?.let { PlatformType.TWITCH.toStreamingPlatform(it.lowercase()) }
            field = value
        }

    /**
     * The numeric Twitch user id of the linked account. Streams and channel events are looked up
     * by it; [twitchName] is only for display (it may be the id itself when the name could not be
     * resolved).
     */
    @Volatile
    var twitchId: String? = null

    override fun getStreamingPlatform(type: PlatformType): StreamingPlatform? = when (type) {
        PlatformType.TWITCH -> twitchPlatform
    }

    override fun toString(): String {
        return "CoreContentCreator(minecraftUuid=$minecraftUuid, twitchName=$twitchName, twitchId=$twitchId)"
    }
}
