package dev.slne.surf.core.paper.deathmessages.listeners

import dev.slne.surf.core.paper.coroutine.launchIo
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.paper.event.common.death.PlayerDeathMessageEvent
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.repository.DeathRepository
import dev.slne.surf.core.paper.deathmessages.deathmessages.DeathMessageProvider
import dev.slne.surf.core.paper.deathmessages.hook.SettingsHook
import dev.slne.surf.core.paper.plugin
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.text.Component
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.TNTPrimed
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.PlayerDeathEvent

/**
 * Records every death and replaces the vanilla death message by the translated random one.
 *
 * On [EventPriority.HIGH] the message is only prepared: the vanilla broadcast is suppressed by
 * clearing [PlayerDeathEvent.deathMessage] (not `showDeathMessages`, which also empties the death
 * screen) and the death screen shows the new message in the player's language. Recording and
 * broadcasting happen on [EventPriority.MONITOR] once no plugin cancelled the death any more. The
 * inventory is read there too: Paper clears it only after the event.
 */
object PlayerDeathListener : Listener {

    /** What [onPlayerDeath] prepared for [onPlayerDeathFinal]; removed there, cancelled or not. */
    private class Prepared(val vanillaMessage: Component?, val broadcast: Broadcast?)

    /** The message to broadcast: [replaced] by a listener of [PlayerDeathMessageEvent] or rendered per receiver. */
    private class Broadcast(val replaced: Component?, val render: (String) -> Component)

    private val prepared = ConcurrentHashMap<PlayerDeathEvent, Prepared>()

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlayerDeath(event: PlayerDeathEvent) {
        val vanillaMessage = event.deathMessage()
        prepared[event] = Prepared(vanillaMessage, prepareBroadcast(event, vanillaMessage))
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerDeathFinal(event: PlayerDeathEvent) {
        val state = prepared.remove(event)
        if (event.isCancelled) return

        // no state: the death was cancelled on HIGH and revived later; record it all the same
        saveDeath(event.player, state?.vanillaMessage ?: event.deathMessage(), event.keepInventory)
        state?.broadcast?.let(::broadcast)
    }

    /**
     * Picks the message of this death and lets listeners of [PlayerDeathMessageEvent] replace it;
     * `null` when nothing is to be broadcast (death messages off by game rule, or the event was
     * cancelled).
     */
    private fun prepareBroadcast(event: PlayerDeathEvent, vanillaMessage: Component?): Broadcast? {
        if (!event.showDeathMessages) return null

        val player = event.player
        val damageCause = player.lastDamageCause?.cause

        val killerEntity: Entity? =
            when (val damageEntity = event.damageSource.directEntity) {
                is Projectile -> (damageEntity.shooter as? LivingEntity)
                is LivingEntity, is TNTPrimed -> damageEntity
                else -> null
            }

        val deathMessage = DeathMessageProvider.choose(player, damageCause, killerEntity)
        val hover = vanillaMessage?.colorIfAbsent(Colors.GRAY)
        val render = { language: String -> deathMessage.render(language).hoverEvent(hover) }

        // Listeners of the event see (and may replace) the message in the fallback language.
        val original = render(Languages.FALLBACK)
        val messageEvent = PlayerDeathMessageEvent(player, original, damageCause ?: EntityDamageEvent.DamageCause.CUSTOM)
        // no vanilla broadcast; the death screen still shows the vanilla message, or the new one below
        event.deathMessage(null)
        event.deathScreenMessageOverride(vanillaMessage)
        if (!messageEvent.call()) return null

        val replaced = messageEvent.message.takeIf { it !== original }
        event.deathScreenMessageOverride(replaced ?: render(SurfTranslations.language(player.uniqueId)))
        return Broadcast(replaced, render)
    }

    /** Sends the message to every player who has death messages enabled, in their own language. */
    private fun broadcast(message: Broadcast) {
        forEachPlayer { receiver ->
            if (SettingsHook.hasDeathMessagesEnabled(receiver.uniqueId)) {
                receiver.sendMessage(message.replaced ?: message.render(SurfTranslations.language(receiver.uniqueId)))
            }
        }
    }

    private fun saveDeath(player: Player, originalMessage: Component?, isKeepInventory: Boolean) {
        val uuid = player.uniqueId
        val location = player.location
        val now = OffsetDateTime.now()
        // a deep copy on the event thread: the live stacks are dropped (or cleared) right after the event
        val inventory = player.inventory.contents.map { it?.clone() }.toTypedArray()

        plugin.launchIo {
            val death = Death(
                playerUuid = uuid,
                deathUuid = DeathRepository.createDeathUuid(),
                worldUuid = location.world.uid,
                x = location.x,
                y = location.y,
                z = location.z,
                server = ConfigStore.identity.server,
                diedAt = now,
                reason = originalMessage,
                isKeepInventory = isKeepInventory,
                deathInventory = inventory,
            )

            DeathRepository.saveDeath(death)
        }
    }
}
