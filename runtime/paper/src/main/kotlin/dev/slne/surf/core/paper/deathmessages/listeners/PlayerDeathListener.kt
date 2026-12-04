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
import dev.slne.surf.core.paper.deathmessages.deathmessages.DeathMessageVariant
import dev.slne.surf.core.paper.deathmessages.hook.SettingsHook
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.vanish.util.maySee
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import java.time.OffsetDateTime
import java.util.*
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
 *
 * Vanish: a vanished dead player is announced only to players who may see them, a vanished killer is
 * named only to players who may see them (the others get the message of the cause of death).
 */
object PlayerDeathListener : Listener {

    /** What [onPlayerDeath] prepared for [onPlayerDeathFinal]; removed there, cancelled or not. */
    private class Prepared(val vanillaMessage: Component?, val broadcast: Broadcast?)

    /**
     * The message to broadcast: [replaced] by a listener of [PlayerDeathMessageEvent] or rendered per
     * receiver. [victim] and the [hiddenKiller] (a vanished player killer) are left out for receivers
     * who may not see them: no message without the victim, [renderWithoutKiller] without the killer.
     */
    private class Broadcast(
        val replaced: Component?,
        val render: (String) -> Component,
        val victim: UUID,
        val hiddenKiller: UUID?,
        val renderWithoutKiller: (String) -> Component,
    )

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

        // A vanished killer is named to nobody who may not see them: not in the text, not in the
        // hover (the vanilla message names them too), not to other plugins.
        val hiddenKiller = (killerEntity as? Player)?.uniqueId?.takeIf { VanishedPlayers.isVanished(it) }
        val renderWithoutKiller = if (hiddenKiller == null) {
            render
        } else {
            val withoutKiller = DeathMessageProvider.choose(player, damageCause, null)
            val renderWithout = { language: String -> withoutKiller.render(language) }
            renderWithout
        }

        // Listeners of the event see (and may replace) the message in the fallback language.
        val original = renderWithoutKiller(Languages.FALLBACK)
        val messageEvent = PlayerDeathMessageEvent(player, original, damageCause ?: EntityDamageEvent.DamageCause.CUSTOM)
        // no vanilla broadcast; the death screen still shows the vanilla message, or the new one below
        event.deathMessage(null)
        val victimSeesKiller = hiddenKiller == null || player.maySee(hiddenKiller)
        val language = SurfTranslations.language(player.uniqueId)
        event.deathScreenMessageOverride(if (victimSeesKiller) vanillaMessage else renderWithoutKiller(language))
        if (!messageEvent.call()) return null

        val replaced = messageEvent.message.takeIf { it !== original }
        event.deathScreenMessageOverride(replaced ?: if (victimSeesKiller) render(language) else renderWithoutKiller(language))
        return Broadcast(replaced, render, player.uniqueId, hiddenKiller, renderWithoutKiller)
    }

    /**
     * Sends the message to every player who has death messages enabled, in their own language,
     * except to players who may not see the dead player; players who may not see a vanished killer
     * get the message without them (see [DeathMessageVariant]).
     */
    private fun broadcast(message: Broadcast) {
        forEachPlayer { receiver ->
            if (!SettingsHook.hasDeathMessagesEnabled(receiver.uniqueId)) return@forEachPlayer

            val variant = DeathMessageVariant.of(
                seesVictim = receiver.maySee(message.victim),
                seesKiller = message.hiddenKiller?.let(receiver::maySee) ?: true,
            )
            val language by lazy { SurfTranslations.language(receiver.uniqueId) }
            // A replacement by another plugin was made from the message without a hidden killer.
            when (variant) {
                DeathMessageVariant.NONE -> Unit
                DeathMessageVariant.FULL -> receiver.sendMessage(message.replaced ?: message.render(language))
                DeathMessageVariant.WITHOUT_KILLER ->
                    receiver.sendMessage(message.replaced ?: message.renderWithoutKiller(language))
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
