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
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.event.HoverEvent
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
 * Vanish: a vanished dead player is announced only to players who may see them. A vanished player
 * credited with the death in any way (the killer, a projectile's shooter, the one who lit the TNT,
 * the causing entity, the last attacker, anyone the vanilla message names) is named only to players
 * who may see them: the others get the message without the vanilla hover, by the cause of death
 * when the vanished player is the killer of the text.
 */
object PlayerDeathListener : Listener {

    /** What [onPlayerDeath] prepared for [onPlayerDeathFinal]; removed there, cancelled or not. */
    private class Prepared(val vanillaMessage: Component?, val broadcast: Broadcast?)

    /**
     * The message to broadcast: [replaced] by a listener of [PlayerDeathMessageEvent] or rendered per
     * receiver. [victim] and the [hiddenKillers] (vanished players credited with the death) are left
     * out for receivers who may not see them: no message without the victim, [renderWithoutKiller]
     * for a receiver who may not see one of the hidden killers.
     */
    private class Broadcast(
        val replaced: Component?,
        val render: (String) -> Component,
        val victim: UUID,
        val hiddenKillers: Set<UUID>,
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

        val directEntity = event.damageSource.directEntity
        val killerEntity: Entity? =
            when (val damageEntity = directEntity) {
                is Projectile -> (damageEntity.shooter as? LivingEntity)
                is LivingEntity, is TNTPrimed -> damageEntity
                else -> null
            }

        val deathMessage = DeathMessageProvider.choose(player, damageCause, killerEntity)
        val hover = vanillaMessage?.colorIfAbsent(Colors.GRAY)
        val render = { language: String -> deathMessage.render(language).hoverEvent(hover) }

        // A vanished player credited with the death is named to nobody who may not see them: not in
        // the text, not in the hover (the vanilla message names the causing entity and the last
        // attacker too, e.g. "blown up by", "doomed to fall by", "whilst fighting"), not to other
        // plugins.
        val credited = buildSet {
            (killerEntity as? Player)?.let { add(it.uniqueId) }
            (event.damageSource.causingEntity as? Player)?.let { add(it.uniqueId) }
            ((directEntity as? TNTPrimed)?.source as? Player)?.let { add(it.uniqueId) }
            player.killer?.let { add(it.uniqueId) }
            addAll(namedEntities(vanillaMessage))
            remove(player.uniqueId)
        }
        val hiddenKillers = credited.filterTo(hashSetOf()) { VanishedPlayers.isVanished(it) }
        val renderWithoutKiller = if (hiddenKillers.isEmpty()) {
            render
        } else {
            // no hover: the vanilla message would name them; the text names only a visible killer
            val textKillerHidden = (killerEntity as? Player)?.uniqueId in hiddenKillers
            val withoutKiller = if (textKillerHidden) DeathMessageProvider.choose(player, damageCause, null) else deathMessage
            val renderWithout = { language: String -> withoutKiller.render(language) }
            renderWithout
        }

        // Listeners of the event see (and may replace) the message in the fallback language.
        val original = renderWithoutKiller(Languages.FALLBACK)
        val messageEvent = PlayerDeathMessageEvent(player, original, damageCause ?: EntityDamageEvent.DamageCause.CUSTOM)
        // no vanilla broadcast; the death screen still shows the vanilla message, or the new one below
        event.deathMessage(null)
        val victimSeesKiller = hiddenKillers.all(player::maySee)
        val language = SurfTranslations.language(player.uniqueId)
        event.deathScreenMessageOverride(if (victimSeesKiller) vanillaMessage else renderWithoutKiller(language))
        if (!messageEvent.call()) return null

        val replaced = messageEvent.message.takeIf { it !== original }
        event.deathScreenMessageOverride(replaced ?: if (victimSeesKiller) render(language) else renderWithoutKiller(language))
        return Broadcast(replaced, render, player.uniqueId, hiddenKillers, renderWithoutKiller)
    }

    /**
     * Sends the message to every player who has death messages enabled, in their own language,
     * except to players who may not see the dead player; players who may not see a vanished player
     * credited with the death get the message without them (see [DeathMessageVariant]).
     */
    private fun broadcast(message: Broadcast) {
        forEachPlayer { receiver ->
            if (!SettingsHook.hasDeathMessagesEnabled(receiver.uniqueId)) return@forEachPlayer

            val variant = DeathMessageVariant.of(
                seesVictim = receiver.maySee(message.victim),
                seesKiller = message.hiddenKillers.all(receiver::maySee),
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

/**
 * The uuids of the entities [message] names. Vanilla gives the name of every entity in a death
 * message (`Entity.getDisplayName`) a `show_entity` hover, also for the last attacker of the combat
 * tracker, so this finds everyone the vanilla message credits.
 */
internal fun namedEntities(message: Component?): Set<UUID> {
    val found = hashSetOf<UUID>()
    fun visit(component: Component) {
        val hover = component.hoverEvent()
        if (hover?.action() == HoverEvent.Action.SHOW_ENTITY) found += (hover.value() as HoverEvent.ShowEntity).id()
        if (component is TranslatableComponent) component.arguments().forEach { visit(it.asComponent()) }
        component.children().forEach(::visit)
    }
    message?.let(::visit)
    return found
}
