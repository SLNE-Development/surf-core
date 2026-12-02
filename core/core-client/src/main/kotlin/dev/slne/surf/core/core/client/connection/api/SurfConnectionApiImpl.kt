package dev.slne.surf.core.core.client.connection.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.connection.SocialConnection
import dev.slne.surf.core.api.connection.SurfConnectionApi
import dev.slne.surf.core.api.connection.impl.DiscordConnection
import dev.slne.surf.core.api.connection.impl.TwitchConnection
import dev.slne.surf.core.core.client.connection.service.SocialConnectionsService
import java.util.*

@AutoService(SurfConnectionApi::class)
class SurfConnectionApiImpl : SurfConnectionApi {
    override suspend fun <T : SocialConnection> findConnection(
        uuid: UUID,
        connectionClass: Class<T>
    ): T? = SocialConnectionsService.findConnection(connectionClass, uuid)

    override suspend fun findDiscordConnection(uuid: UUID): DiscordConnection? =
        SocialConnectionsService.findConnection(DiscordConnection::class.java, uuid)

    override suspend fun findTwitchConnection(uuid: UUID): TwitchConnection? =
        SocialConnectionsService.findConnection(TwitchConnection::class.java, uuid)
}
