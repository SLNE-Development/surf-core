package dev.slne.surf.core.core.client

import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.player.KnownPlayerNames
import dev.slne.surf.core.core.client.util.resolvePlayerUuid
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.SurfCoreApiImpl
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/** The [dev.slne.surf.core.api.SurfCoreApi] of every client platform. */
abstract class SurfCoreApiClientImpl : SurfCoreApiImpl() {
    override suspend fun player(name: String): SurfPlayer? = resolvePlayerUuid(name)?.let(::SurfPlayer)

    override fun canSee(viewer: PlayerViewer, player: SurfPlayer): Boolean =
        PlayerVisibility.network.canSee(viewer, player.uuid)

    override fun knownPlayerNames(prefix: String, limit: Int): List<String> =
        KnownPlayerNames.findByPrefix(prefix, limit)

    override fun translate(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Component =
        audience.translate(key, *placeholders)
}
