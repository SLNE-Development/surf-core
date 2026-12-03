package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.service.WorldService
import org.bukkit.World
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPortalEvent
import org.bukkit.event.player.PlayerPortalEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.world.WorldLoadEvent

object WorldListener : Listener {
    /** Worlds loaded after the start (`world load`, other plugins); the others migrate on enable. */
    @EventHandler
    fun onWorldLoad(event: WorldLoadEvent) {
        WorldService.migrateKeys(event.world)
    }
}

/**
 * The world lock (`/surfcore essentials world lock`) on Paper: every way into a locked world is
 * refused unless the player has [CorePermissions.Essentials.WORLD_BYPASS], whether by portal or
 * by teleport (`/spawn <world>`, `/back`, `/tp`, `world join`, other plugins). CanvasMC fires its
 * own async events instead, see [CanvasListener].
 */
object WorldLockListener : Listener {
    /** Entities other than players (Paper fires [PlayerPortalEvent] for players). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPortal(event: EntityPortalEvent) {
        if (denyWorldEntry(event.entity, event.from.world, event.to?.world, portal = true)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlayerPortal(event: PlayerPortalEvent) {
        if (denyWorldEntry(event.player, event.from.world, event.to.world, portal = true)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlayerTeleport(event: PlayerTeleportEvent) {
        if (denyWorldEntry(event.player, event.from.world, event.to.world, portal = false)) event.isCancelled = true
    }
}

/** The outcome of an entity entering a world, see [worldEntry]. */
internal enum class WorldEntry { ALLOWED, BYPASSED, DENIED }

/**
 * Whether an entity may change into a world: staying in the same world or entering an unlocked
 * one is always allowed; a locked one only for players with the bypass.
 */
internal fun worldEntry(sameWorld: Boolean, locked: Boolean, isPlayer: Boolean, hasBypass: Boolean): WorldEntry =
    when {
        sameWorld || !locked -> WorldEntry.ALLOWED
        isPlayer && hasBypass -> WorldEntry.BYPASSED
        else -> WorldEntry.DENIED
    }

/**
 * Applies the world lock to [entity] going from [from] to [to], tells a player why or that the
 * lock was bypassed, and returns whether the move must be cancelled.
 */
internal fun denyWorldEntry(entity: Entity, from: World?, to: World?, portal: Boolean): Boolean {
    if (to == null) return false
    val player = entity as? Player
    val entry = worldEntry(
        sameWorld = from == to,
        locked = WorldService.isLocked(to),
        isPlayer = player != null,
        hasBypass = player?.hasPermission(CorePermissions.Essentials.WORLD_BYPASS) == true,
    )
    when (entry) {
        WorldEntry.ALLOWED -> Unit
        WorldEntry.BYPASSED -> if (portal) player?.sendTranslated("essentials.listener.portal-bypassed")
        WorldEntry.DENIED -> player?.sendTranslated(worldLockedKey(to, portal), "world" to to.name)
    }
    return entry == WorldEntry.DENIED
}

/** The message for entering the locked [world] through a portal or a teleport. */
internal fun worldLockedKey(world: World, portal: Boolean): String = when (world.environment) {
    World.Environment.NETHER -> "essentials.listener.portal-nether-locked"
    World.Environment.THE_END -> "essentials.listener.portal-end-locked"
    else -> if (portal) "essentials.listener.portal-locked" else "essentials.listener.world-locked"
}
