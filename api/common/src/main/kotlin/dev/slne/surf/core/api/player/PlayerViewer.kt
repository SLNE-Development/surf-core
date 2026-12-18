package dev.slne.surf.core.api.player

import java.util.*

/**
 * Whoever asks about other players (a command sender, a suggestion request), independent of the
 * platform. Lookups that take a viewer only return players this viewer may see: a vanished player
 * is hidden from everybody except themself, staff whose vanish priority is high enough and the
 * console, and a hidden player looks exactly like an offline one.
 *
 * Platforms create viewers from their senders (`CommandSender.asPlayerViewer()` on Paper, …).
 *
 * @property uuid the player's uuid, `null` for the console and other non-player senders
 * @param permissions the sender's permission check
 * @param grantedPermissions the permission nodes the sender holds with value `true`; read at most
 * once, and only when a vanished player has to be judged
 */
public class PlayerViewer(
    public val uuid: UUID?,
    private val permissions: (String) -> Boolean,
    grantedPermissions: () -> Sequence<String> = { emptySequence() },
) {
    public fun hasPermission(permission: String): Boolean = permissions(permission)

    /** The permission nodes the viewer holds with value `true`. */
    public val grantedPermissions: List<String> by lazy { grantedPermissions().toList() }

    public companion object {
        /** The console and every other sender that is no player: sees everybody. */
        public val CONSOLE: PlayerViewer = PlayerViewer(null, { true })
    }
}
