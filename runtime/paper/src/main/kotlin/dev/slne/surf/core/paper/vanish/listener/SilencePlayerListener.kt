package dev.slne.surf.core.paper.vanish.listener

import com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent
import com.destroystokyo.paper.event.server.PaperServerListPingEvent
import dev.slne.surf.api.paper.event.cancel
import dev.slne.surf.core.paper.vanish.service.VanishService
import dev.slne.surf.core.paper.vanish.util.isVanished
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockReceiveGameEvent
import org.bukkit.event.block.EntityBlockFormEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityMountEvent
import org.bukkit.event.entity.EntityTargetEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.player.*
import org.bukkit.event.raid.RaidTriggerEvent

/**
 * Keeps a vanished player from giving themselves away through the world: no pickups, pressure
 * plates, mob targets, drops, raids, damage, hunger, sculk sensors, bucket use or mounting, and the
 * server list does not count them. Sleeping, mob spawning, collisions and current mob targets are
 * handled by `VanishService.applyWorldState`.
 */
object SilencePlayerListener : Listener {
    @EventHandler
    fun onPickup(event: PlayerAttemptPickupItemEvent) {
        if (event.player.isVanished) {
            event.cancel()
        }
    }

    @EventHandler
    fun onPressurePlateActive(event: PlayerInteractEvent) {
        if (!event.player.isVanished) {
            return
        }

        if (event.action != Action.PHYSICAL) {
            return
        }

        event.cancel()
    }

    @EventHandler
    fun onEntityTarget(event: EntityTargetEvent) {
        val target = event.target as? Player ?: return

        if (target.isVanished) {
            event.cancel()
        }
    }


    @EventHandler
    fun onDrop(event: PlayerDropItemEvent) {
        if (event.player.isVanished) {
            event.cancel()
        }
    }

    @EventHandler
    fun onPickupArrow(event: PlayerPickupArrowEvent) {
        if (event.player.isVanished) {
            event.cancel()
        }
    }

    @EventHandler
    fun onRaidTrigger(event: RaidTriggerEvent) {
        if (event.player.isVanished) {
            event.cancel()
        }
    }

    @EventHandler
    fun onBlockForm(event: EntityBlockFormEvent) {
        val entity = event.entity

        if (entity is Player) {
            if (entity.isVanished) {
                event.cancel()
            }
        }
    }

    @EventHandler
    fun onFoodChange(event: FoodLevelChangeEvent) {
        val entity = event.entity

        if (entity is Player) {
            if (entity.isVanished) {
                event.cancel()
            }
        }
    }

    @EventHandler
    fun onXpPickup(event: PlayerPickupExperienceEvent) {
        if (event.player.isVanished) {
            event.cancel()
        }
    }

    @EventHandler
    fun onDamage(event: EntityDamageEvent) {
        val entity = event.entity

        if (entity is Player) {
            if (entity.isVanished) {
                event.cancel()
            }
        }
    }

    @EventHandler
    fun onBucketFill(event: PlayerBucketFillEvent) {
        if (event.player.isVanished) {
            event.cancel()
        }
    }

    @EventHandler
    fun onBucketEmpty(event: PlayerBucketEmptyEvent) {
        if (event.player.isVanished) {
            event.cancel()
        }
    }

    @EventHandler
    fun onEntityMount(event: EntityMountEvent) {
        val entity = event.entity

        if (entity is Player) {
            if (entity.isVanished) {
                event.cancel()
            }
        }
    }

    /** Sculk sensors and shriekers do not notice a vanished player. */
    @EventHandler
    fun onGameEvent(event: BlockReceiveGameEvent) {
        val entity = event.entity as? Player ?: return

        if (entity.isVanished) {
            event.cancel()
        }
    }

    /** The server list shows neither the vanished players of this server nor counts them. */
    @EventHandler(priority = EventPriority.HIGH)
    fun onServerListPing(event: PaperServerListPingEvent) {
        val vanished = VanishService.allOnline()
        if (vanished.isEmpty()) return

        val uuids = vanished.mapTo(HashSet()) { it.uniqueId }
        event.listedPlayers.removeIf { it.id in uuids }
        event.numPlayers = (event.numPlayers - vanished.size).coerceAtLeast(0)
    }
}
