package dev.slne.surf.core.core.client

import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.KnownSurfServer
import dev.slne.surf.core.core.client.server.ServerCatalog
import dev.slne.surf.core.core.client.player.KnownPlayerNames
import dev.slne.surf.core.core.client.util.resolvePlayerUuid
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.SurfCoreApiImpl

/** The [dev.slne.surf.core.api.SurfCoreApi] of every client platform. */
abstract class SurfCoreApiClientImpl : SurfCoreApiImpl() {
    override suspend fun player(name: String): SurfPlayer? = resolvePlayerUuid(name)?.let(::SurfPlayer)

    override fun canSee(viewer: PlayerViewer, player: SurfPlayer): Boolean =
        PlayerVisibility.network.canSee(viewer, player.uuid)

    override suspend fun knownServer(name: String): KnownSurfServer? = ServerCatalog.find(name)

    override suspend fun knownServers(): List<KnownSurfServer> = ServerCatalog.findAll()

    override fun knownPlayerNames(prefix: String, limit: Int): List<String> =
        KnownPlayerNames.findByPrefix(prefix, limit)
}
