package dev.slne.surf.core.velocity.premium.listener

import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.scheduler.ScheduledTask
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.premium.config.premiumConfig
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.luckperms.api.actionlog.Action
import net.luckperms.api.event.EventBus
import net.luckperms.api.event.log.LogNotifyEvent

private const val HANDLED_ACTION_TTL_MILLIS = 60_000L
private const val RECENT_PREMIUM_TTL_MILLIS = 1_500L

private val PRIORITY_NOTIFICATION_DELAY = Duration.ofMillis(RECENT_PREMIUM_TTL_MILLIS)

/** `parent addtemp <group>`; the group is matched against [premiumConfig] afterwards. */
private val ADD_TEMP_PARENT_REGEX = Regex(
    pattern = "\\bparent\\s+addtemp\\s+(\\S+)",
    options = setOf(RegexOption.IGNORE_CASE),
)

private val PURCHASE_SOUND = Sound.sound(
    Key.key("minecraft:entity.player.levelup"),
    Sound.Source.MASTER,
    1.0f,
    1.2f,
)

class PremiumPurchaseListener(
    eventBus: EventBus,
) : AutoCloseable {
    private val handledActions = ConcurrentHashMap<String, Long>()
    private val pendingPriorityNotifications = ConcurrentHashMap<UUID, ScheduledTask>()
    private val recentPremiumNotifications = ConcurrentHashMap<UUID, Long>()

    private val subscription = eventBus.subscribe(plugin, LogNotifyEvent::class.java, ::onLogNotify)

    /** Unsubscribes from LuckPerms and drops notifications not sent yet. */
    override fun close() {
        subscription.close()
        pendingPriorityNotifications.values.forEach(ScheduledTask::cancel)
        pendingPriorityNotifications.clear()
    }

    private fun onLogNotify(event: LogNotifyEvent) {
        if (event.origin != LogNotifyEvent.Origin.REMOTE) return

        val entry = event.entry
        if (!entry.source.name.wasSentFromTebex()) return

        val purchasedBenefit = entry.purchasedBenefit() ?: return
        val targetUniqueId = entry.target.uniqueId.orElse(null) ?: return
        val player = plugin.proxy.getPlayer(targetUniqueId).orElse(null) ?: return
        if (!entry.markHandled()) return

        if (purchasedBenefit == PurchasedBenefit.PRIORITY) {
            if (targetUniqueId.hasRecentPremiumNotification()) return

            pendingPriorityNotifications.remove(targetUniqueId)?.cancel()
            val task = plugin.proxy.scheduler
                .buildTask(plugin, Runnable {
                    pendingPriorityNotifications.remove(targetUniqueId)
                    if (targetUniqueId.hasRecentPremiumNotification()) return@Runnable

                    player.sendPurchaseNotification(purchasedBenefit)
                })
                .delay(PRIORITY_NOTIFICATION_DELAY)
                .schedule()

            pendingPriorityNotifications[targetUniqueId] = task
            return
        }

        pendingPriorityNotifications.remove(targetUniqueId)?.cancel()
        recentPremiumNotifications[targetUniqueId] = System.currentTimeMillis()
        player.sendPurchaseNotification(purchasedBenefit)
    }

    private fun Action.markHandled(): Boolean {
        val now = System.currentTimeMillis()
        handledActions.entries.removeIf { (_, handledAt) -> now - handledAt > HANDLED_ACTION_TTL_MILLIS }
        recentPremiumNotifications.entries.removeIf { (_, notifiedAt) -> now - notifiedAt > RECENT_PREMIUM_TTL_MILLIS }

        return handledActions.putIfAbsent(actionKey(), now) == null
    }

    private fun UUID.hasRecentPremiumNotification(): Boolean {
        val notifiedAt = recentPremiumNotifications[this] ?: return false
        return System.currentTimeMillis() - notifiedAt <= RECENT_PREMIUM_TTL_MILLIS
    }

    private fun Action.actionKey() = listOf(
        timestamp.toEpochMilli().toString(),
        source.name,
        target.uniqueId.orElse(null)?.toString().orEmpty(),
        description,
    ).joinToString(":")
}

private fun Player.sendPurchaseNotification(
    purchasedBenefit: PurchasedBenefit,
) {
    val benefit = SurfTranslations.translator.raw(purchasedBenefit.key, language())
    sendTranslated("premium.purchase.thanks", "benefit" to benefit)
    playSound(PURCHASE_SOUND, Sound.Emitter.self())
}

private fun String.wasSentFromTebex(): Boolean {
    val normalized = trim()
    val source = premiumConfig.tebexSource

    return normalized.equals(source, ignoreCase = true) ||
        normalized.substringAfterLast('@').equals(source, ignoreCase = true)
}

private enum class PurchasedBenefit(
    val key: String,
) {
    PREMIUM("premium.purchase.benefit-premium"),
    PRIORITY("premium.purchase.benefit-priority"),
}

/** The benefit a `parent addtemp <group>` action of Tebex grants, for the groups of [premiumConfig]. */
private fun Action.purchasedBenefit(): PurchasedBenefit? {
    val config = premiumConfig
    val match = ADD_TEMP_PARENT_REGEX.find(description) ?: return null
    val groupName = match.groupValues[1]

    return when {
        groupName.equals(config.premiumGroup, ignoreCase = true) -> PurchasedBenefit.PREMIUM
        groupName.equals(config.priorityGroup, ignoreCase = true) -> PurchasedBenefit.PRIORITY
        else -> null
    }
}
