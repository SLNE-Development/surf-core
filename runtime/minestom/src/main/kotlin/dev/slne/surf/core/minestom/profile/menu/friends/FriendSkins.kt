package dev.slne.surf.core.minestom.profile.menu.friends

import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.core.client.profile.menu.friends.SkinLookups
import java.util.*
import net.minestom.server.entity.PlayerSkin

/**
 * The skins on the player heads of the friends menus. Offline players have no skin on the
 * server, so it is fetched from Mojang before a menu opens ([preload]) and kept for a while;
 * [skin] then answers from that cache.
 *
 * `PlayerSkin.fromUuid` blocks without a timeout of its own; [SkinLookups] runs it detached, so a
 * menu waits at most five seconds for it, and remembers failures for a few minutes.
 */
object FriendSkins {
    private val lookups = SkinLookups<PlayerSkin>()

    /** Fetches the skins of [players] that are offline and not cached yet, in parallel. */
    suspend fun preload(players: Collection<UUID>) {
        lookups.preload(players.filter { ConnectionManager.getOnlinePlayerByUuid(it) == null }) { uuid ->
            PlayerSkin.fromUuid(uuid.toString())
        }
    }

    /** The skin of [uuid]: the one of the connected player, else the fetched one, `null` if unknown. */
    fun skin(uuid: UUID): PlayerSkin? =
        ConnectionManager.getOnlinePlayerByUuid(uuid)?.skin ?: lookups.cached(uuid)
}
