package dev.slne.surf.core.paper.vanish.util

import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.client.vanish.VanishSight
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.vanish.service.VanishService
import java.util.*
import org.bukkit.OfflinePlayer
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.metadata.FixedMetadataValue

/** Whether this player is vanished anywhere in the network. */
val OfflinePlayer.isVanished: Boolean get() = VanishService.isVanished(uniqueId)

val Player.currentTarget get() = VanishService.current(this)

/** The permission nodes this player holds with value `true`. */
fun Player.grantedPermissions(): Sequence<String> =
    effectivePermissions.asSequence().filter { it.value }.map { it.permission }

/** This player's vanish priority as a viewer, see [VanishSight.viewerPriority]. */
fun Player.viewerVanishPriority(): Int? = VanishSight.viewerPriority(grantedPermissions(), ::hasPermission)

/** The priority this player is hidden with when vanishing, see [VanishSight.targetPriority]. */
fun Player.targetVanishPriority(): Int = VanishSight.targetPriority(grantedPermissions())

/**
 * Whether this sender may see the player identified by [target] right now: the network-wide rule
 * of [PlayerVisibility.canSee] (always for a player who is not vanished). Every decision about
 * showing a player on Paper (entities, tab list, nametags, commands, death messages) uses this.
 */
fun CommandSender.maySee(target: UUID, visibility: PlayerVisibility = PlayerVisibility.network): Boolean =
    visibility.canSee(asPlayerViewer(), target)

/**
 * Whether this player would see [target] while [target] is vanished, see [VanishSight.canSee]: the
 * target's priority is the one stored network-wide in [VanishedPlayers] while they are vanished,
 * otherwise the one they would vanish with. Used while a vanish or reappear is carried out, when
 * the stored state is about to change; for "may see now" use [maySee].
 */
fun Player.canVanishSee(target: Player): Boolean = VanishSight.canSee(
    viewerIsTarget = uniqueId == target.uniqueId,
    viewerHasBypass = hasPermission(CorePermissions.Vanish.VANISH_BYPASS),
    viewerPriority = viewerVanishPriority(),
    targetPriority = VanishedPlayers.vanishPriority(target.uniqueId) ?: target.targetVanishPriority(),
)

@Suppress("DEPRECATION")
fun Player.setMetaVanished(vanished: Boolean) {
    if (vanished) {
        this.setMetadata("vanished", FixedMetadataValue(plugin, true))
    } else {
        this.removeMetadata("vanished", plugin)
    }
}
