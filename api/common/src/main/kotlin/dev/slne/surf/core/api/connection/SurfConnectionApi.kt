package dev.slne.surf.core.api.connection

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.connection.impl.DiscordConnection
import dev.slne.surf.core.api.connection.impl.TwitchConnection
import java.util.*

private val instance = requiredFeatureService<SurfConnectionApi>("connection")

/**
 * Entry point to the social media accounts (Discord, Twitch) players linked to their Minecraft
 * account.
 *
 * Everything about a single player is also available through [ConnectionCapability].
 */
public interface SurfConnectionApi {

    /**
     * The connection of type [connectionClass] the player identified by [uuid] linked, or `null`
     * if they did not link one or the type is not supported.
     */
    public suspend fun <T : SocialConnection> findConnection(uuid: UUID, connectionClass: Class<T>): T?

    /** The Discord account the player identified by [uuid] linked, or `null`. */
    public suspend fun findDiscordConnection(uuid: UUID): DiscordConnection?

    /** The Twitch account the player identified by [uuid] linked, or `null`. */
    public suspend fun findTwitchConnection(uuid: UUID): TwitchConnection?

    public companion object : SurfConnectionApi by instance {
        public val INSTANCE: SurfConnectionApi get() = instance
    }
}
