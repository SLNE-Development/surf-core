package dev.slne.surf.core.paper.deathmessages.listeners

import dev.slne.surf.core.paper.coroutine.launchIo
import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.paper.event.common.death.PlayerDeathMessageEvent
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.repository.DeathRepository
import dev.slne.surf.core.paper.deathmessages.deathmessages.DeathMessageProvider
import dev.slne.surf.core.paper.deathmessages.hook.SettingsHook
import dev.slne.surf.core.paper.plugin
import java.time.OffsetDateTime
import java.util.*
import kotlin.time.Duration.Companion.minutes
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
import org.bukkit.inventory.ItemStack

object PlayerDeathListener : Listener {

    private val inventorySnapshots = Caffeine.newBuilder()
        .expireAfterWrite(3.minutes)
        .maximumSize(10_000)
        .build<UUID, Array<ItemStack?>>()

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return

        val snapshot = player.inventory.contents.clone()
        inventorySnapshots.put(player.uniqueId, snapshot)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlayerDeath(event: PlayerDeathEvent) {
        saveDeath(
            event.player,
            event.deathMessage(),
            event.keepInventory
        )

        broadcastDeathMessage(event)
    }

    /**
     * Sends the death message to every player who has death messages enabled, each in their own
     * language (the variant is chosen once). The vanilla message is the hover.
     */
    private fun broadcastDeathMessage(event: PlayerDeathEvent) {
        if (!event.showDeathMessages) return

        val player = event.player
        val damageCause = player.lastDamageCause?.cause

        val killerEntity: Entity? =
            when (val damageEntity = event.damageSource.directEntity) {
                is Projectile -> (damageEntity.shooter as? LivingEntity)
                is LivingEntity, is TNTPrimed -> damageEntity
                else -> null
            }

        val deathMessage = DeathMessageProvider.choose(player, damageCause, killerEntity)
        val vanillaMessage = event.deathMessage()?.colorIfAbsent(Colors.GRAY)
        fun render(language: String) = deathMessage.render(language).hoverEvent(vanillaMessage)

        // Listeners of the event see (and may replace) the message in the fallback language.
        val original = render(Languages.FALLBACK)
        val messageEvent = PlayerDeathMessageEvent(player, original, damageCause ?: EntityDamageEvent.DamageCause.CUSTOM)
        event.showDeathMessages = false
        if (!messageEvent.call()) return

        val replaced = messageEvent.message.takeIf { it !== original }
        event.deathMessage(replaced ?: original)

        forEachPlayer { receiver ->
            if (SettingsHook.hasDeathMessagesEnabled(receiver.uniqueId)) {
                receiver.sendMessage(replaced ?: render(SurfTranslations.language(receiver.uniqueId)))
            }
        }
    }

    private fun saveDeath(player: Player, originalMessage: Component?, isKeepInventory: Boolean) {
        val uuid = player.uniqueId
        val location = player.location
        val now = OffsetDateTime.now()

        plugin.launchIo {
            val death = Death(
                playerUuid = uuid,
                deathUuid = DeathRepository.createDeathUuid(),
                location = location,
                diedAt = now,
                reason = originalMessage,
                isKeepInventory = isKeepInventory,
                deathInventory = inventorySnapshots.getIfPresent(uuid) ?: emptyArray()
            )

            DeathRepository.saveDeath(death)
        }
    }
}
