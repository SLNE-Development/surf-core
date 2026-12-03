package dev.slne.surf.core.paper.profile.menu.friends

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import io.papermc.paper.datacomponent.item.ResolvableProfile
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import dev.slne.surf.api.core.util.logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withTimeoutOrNull
import org.bukkit.Bukkit

/**
 * The player heads of the friends menus. Offline players have no skin on the server, so their
 * profile is resolved against the Mojang session server before a menu opens ([preload]) and kept
 * for a while; [head] then answers from that cache.
 */
@Suppress("UnstableApiUsage")
object FriendHeads {
    private val log = logger()

    private val resolved: Cache<UUID, ResolvableProfile> = Caffeine.newBuilder()
        .maximumSize(2_000)
        .expireAfterWrite(30, TimeUnit.MINUTES)
        .build()

    /**
     * Resolves the skins of [players] (UUID to name) that are not cached yet, in parallel. A head that
     * cannot be resolved is logged and left out; it never keeps a menu from opening.
     */
    suspend fun preload(players: Map<UUID, String>) {
        coroutineScope {
            players.filterKeys { resolved.getIfPresent(it) == null }
                .map { (uuid, name) -> async { resolveSafely(uuid, name) } }
                .awaitAll()
        }
    }

    private suspend fun resolveSafely(uuid: UUID, name: String) {
        try {
            resolve(uuid, name)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            log.atWarning().withCause(exception).log("Failed to resolve the head of %s", uuid)
        }
    }

    /** The profile for the head of [uuid]: the resolved one if known, an unresolved one otherwise. */
    fun head(uuid: UUID, name: String): ResolvableProfile =
        resolved.getIfPresent(uuid) ?: unresolved(uuid, name)

    private suspend fun resolve(uuid: UUID, name: String) {
        // Online players carry their textures already.
        Bukkit.getPlayer(uuid)?.let {
            resolved.put(uuid, ResolvableProfile.resolvableProfile(it.playerProfile))
            return
        }

        val profile = withTimeoutOrNull(5.seconds) { unresolved(uuid, name).resolve().await() } ?: return
        resolved.put(uuid, ResolvableProfile.resolvableProfile(profile))
    }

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
