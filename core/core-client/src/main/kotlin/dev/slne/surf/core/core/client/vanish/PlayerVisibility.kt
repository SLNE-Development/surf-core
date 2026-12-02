package dev.slne.surf.core.core.client.vanish

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.player.KnownPlayerNames
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*

/**
 * The one place that decides which online players a viewer (command sender, suggestion request)
 * may learn about; behind [SurfCoreApi.canSee] and every player argument of every platform.
 *
 * A vanished player is hidden from every viewer except (see [VanishSight.canSee])
 * - the vanished player themself,
 * - viewers with [CorePermissions.Vanish.VANISH_BYPASS],
 * - viewers whose vanish priority is at least the vanished player's,
 * - the console.
 *
 * Hidden players are treated as offline: they are not suggested as online players, and resolving
 * one by name as an online player fails exactly like it does for an offline player. Arguments
 * that also accept offline players still suggest and resolve a hidden player, but only among the
 * offline names, so the result looks the same as for any offline player.
 */
class PlayerVisibility(private val vanishPriority: (UUID) -> Int?) {

    /** Whether [viewer] may learn that the player identified by [target] is online. */
    fun canSee(viewer: PlayerViewer, target: UUID): Boolean {
        val targetPriority = vanishPriority(target) ?: return true
        val viewerUuid = viewer.uuid ?: return true

        return VanishSight.canSee(
            viewerIsTarget = viewerUuid == target,
            viewerHasBypass = viewer.hasPermission(CorePermissions.Vanish.VANISH_BYPASS),
            viewerPriority = VanishSight.viewerPriority(viewer.grantedPermissions.asSequence(), viewer::hasPermission),
            targetPriority = targetPriority,
        )
    }

    /** The entries of [players] that [viewer] may see; [uuidOf] identifies each entry. */
    inline fun <T> filterVisible(viewer: PlayerViewer, players: Iterable<T>, uuidOf: (T) -> UUID): List<T> =
        players.filter { canSee(viewer, uuidOf(it)) }

    /** The players online in the network that [viewer] may see. */
    fun onlinePlayers(
        viewer: PlayerViewer,
        online: Collection<SurfPlayer> = SurfCoreApi.onlinePlayers()
    ): List<SurfPlayer> = filterVisible(viewer, online) { it.uuid }

    /**
     * The names of the players online in the network that [viewer] may see and whose name starts
     * with [input] (ignoring case): the suggestions of every online-player argument.
     */
    fun onlinePlayerNames(
        viewer: PlayerViewer,
        input: String = "",
        online: Collection<SurfPlayer> = SurfCoreApi.onlinePlayers(),
        nameOf: (SurfPlayer) -> String? = { it.name },
    ): List<String> = online.mapNotNull { player ->
        val name = nameOf(player) ?: return@mapNotNull null
        name.takeIf { it.startsWith(input, ignoreCase = true) && canSee(viewer, player.uuid) }
    }

    /**
     * The names suggested by every argument that accepts offline players too: the online players
     * [viewer] may see first, then known offline names. A hidden player only shows up among the
     * offline names, exactly like an offline player.
     */
    fun offlinePlayerNames(
        viewer: PlayerViewer,
        input: String,
        limit: Int = SUGGESTION_LIMIT,
        online: Collection<SurfPlayer> = SurfCoreApi.onlinePlayers(),
        nameOf: (SurfPlayer) -> String? = { it.name },
        offlineNamesByPrefix: (prefix: String, limit: Int) -> List<String> = { prefix, max ->
            KnownPlayerNames.findByPrefix(prefix, max)
        }
    ): List<String> {
        val suggestions = ArrayList<String>()
        val onlineNames = TreeSet(String.CASE_INSENSITIVE_ORDER)

        for (name in onlinePlayerNames(viewer, input, online, nameOf)) {
            if (suggestions.size >= limit) break
            suggestions += name
            onlineNames += name
        }

        val remaining = limit - suggestions.size
        if (remaining > 0) {
            for (name in offlineNamesByPrefix(input, remaining + onlineNames.size)) {
                if (suggestions.size >= limit) break
                if (name in onlineNames) continue
                suggestions += name
            }
        }

        return suggestions
    }

    /**
     * The online player called [name] (ignoring case) if [viewer] may see them, `null` when they
     * are offline, unknown or hidden; callers answer `null` with the message they use for an
     * offline or unknown player.
     */
    fun findOnlinePlayer(
        viewer: PlayerViewer,
        name: String,
        lookup: (String) -> SurfPlayer? = { SurfCoreApi.onlinePlayer(it) }
    ): SurfPlayer? = lookup(name)?.takeIf { canSee(viewer, it.uuid) }

    /** The online player identified by [uuid] if [viewer] may see them, `null` otherwise. */
    fun findOnlinePlayer(
        viewer: PlayerViewer,
        uuid: UUID,
        isOnline: (UUID) -> Boolean = { SurfPlayer(it).isOnline }
    ): SurfPlayer? = SurfPlayer(uuid).takeIf { isOnline(uuid) && canSee(viewer, uuid) }

    companion object {
        /** How many names a player argument suggests at most. */
        const val SUGGESTION_LIMIT = 500

        /** The rules applied to the network-wide vanish state of [VanishedPlayers]. */
        val network = PlayerVisibility(VanishedPlayers::vanishPriority)
    }
}
