package dev.slne.surf.core.paper.profile.menu.friends

import dev.slne.surf.core.core.client.profile.menu.friends.SkinLookups
import io.papermc.paper.datacomponent.item.ResolvableProfile
import java.util.*
import kotlinx.coroutines.future.await
import org.bukkit.Bukkit

/**
 * The player heads of the friends menus. Offline players have no skin on the server, so their
 * profile is resolved against the Mojang session server before a menu opens ([preload]) and kept
 * for a while; [head] then answers from that cache. Profiles that cannot be resolved are
 * remembered for a few minutes and never keep a menu from opening (see [SkinLookups]).
 */
@Suppress("UnstableApiUsage")
object FriendHeads {
    private val lookups = SkinLookups<ResolvableProfile>()

    /** Resolves the skins of [players] (UUID to name) that are not cached yet, in parallel. */
    suspend fun preload(players: Map<UUID, String>) {
        val offline = players.filterKeys { uuid ->
            // Online players carry their textures already.
            val online = Bukkit.getPlayer(uuid) ?: return@filterKeys true
            lookups.put(uuid, ResolvableProfile.resolvableProfile(online.playerProfile))
            false
        }

        lookups.preload(offline.keys) { uuid ->
            ResolvableProfile.resolvableProfile(unresolved(uuid, offline.getValue(uuid)).resolve().await())
        }
    }

    /** The profile for the head of [uuid]: the resolved one if known, an unresolved one otherwise. */
    fun head(uuid: UUID, name: String): ResolvableProfile =
        lookups.cached(uuid) ?: unresolved(uuid, name)

    /**
     * A profile of [uuid] still to be resolved. [name] is only passed on if it is a valid player name: the
     * menus fall back to the UUID as the name of a player whose name is unknown, and Paper rejects names longer
     * than 16 characters.
     */
    private fun unresolved(uuid: UUID, name: String): ResolvableProfile =
        ResolvableProfile.resolvableProfile(
            if (isPlayerName(name)) Bukkit.createProfile(uuid, name) else Bukkit.createProfile(uuid)
        )
}

private val PLAYER_NAME = Regex("[A-Za-z0-9_]{1,16}")

/** Whether [name] is a valid player name, which Paper accepts in a profile. */
internal fun isPlayerName(name: String) = PLAYER_NAME.matches(name)
