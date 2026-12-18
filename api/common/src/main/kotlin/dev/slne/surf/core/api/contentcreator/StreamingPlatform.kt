package dev.slne.surf.core.api.contentcreator

import dev.slne.surf.core.api.InternalSurfCoreApi
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.api.contentcreator.platform.PlatformType

/**
 * A streaming platform account of a content creator, e.g. their Twitch channel.
 *
 * Identity is the account ([type] and [name]); [state] changes while the creator goes live or
 * offline, so `equals`/`hashCode` leave it out and the object stays findable in sets and maps.
 * Only surf-core changes [state].
 *
 * @property name The name of the account on the platform, e.g. the Twitch channel name
 * @property type The streaming platform
 */
public class StreamingPlatform(
    public val name: String,
    public val type: PlatformType,
    state: PlatformState = PlatformState.UNKNOWN,
) {
    /** Whether the content creator is currently live on the platform (read it again for updates). */
    @Volatile
    public var state: PlatformState = state
        @InternalSurfCoreApi set

    override fun equals(other: Any?): Boolean =
        this === other || other is StreamingPlatform && other.type == type && other.name == name

    override fun hashCode(): Int = 31 * type.hashCode() + name.hashCode()

    override fun toString(): String = "StreamingPlatform(name=$name, type=$type, state=$state)"
}

/** The account [name] on this streaming platform. */
public fun PlatformType.toStreamingPlatform(name: String, state: PlatformState = PlatformState.UNKNOWN): StreamingPlatform =
    StreamingPlatform(name = name, type = this, state = state)
