package dev.slne.surf.core.velocity.premium.listener

import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.scheduler.ScheduledTask
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.velocity.premium.plugin
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.format.TextDecoration
import net.luckperms.api.actionlog.Action
import net.luckperms.api.event.EventBus
import net.luckperms.api.event.log.LogNotifyEvent

private const val TEBEX_SERVER_NAME = "tebex"
private const val PREMIUM_GROUP = "premium"
private const val PRIORITY_GROUP = "priority"
private const val HANDLED_ACTION_TTL_MILLIS = 60_000L
private const val RECENT_PREMIUM_TTL_MILLIS = 1_500L

private val PRIORITY_NOTIFICATION_DELAY = Duration.ofMillis(RECENT_PREMIUM_TTL_MILLIS)

private val ADD_TEMP_PARENT_REGEX = Regex(
    pattern = "\\bparent\\s+addtemp\\s+($PREMIUM_GROUP|$PRIORITY_GROUP)\\b",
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
) {
    private val handledActions = ConcurrentHashMap<String, Long>()
    private val pendingPriorityNotifications = ConcurrentHashMap<UUID, ScheduledTask>()
    private val recentPremiumNotifications = ConcurrentHashMap<UUID, Long>()

    init {
        eventBus.subscribe(plugin, LogNotifyEvent::class.java, ::onLogNotify)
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
    sendText {
        appendNewline()
        appendSuccessPrefix()
        success("Vielen Dank f\u00fcr deine Unterst\u00fctzung!", TextDecoration.BOLD)
        appendNewline()
        appendInfoPrefix()
        info("Die ")
        variableValue(purchasedBenefit.displayName)
        info(" wurde deinem Account gutgeschrieben")
        appendNewline()
    }
    playSound(PURCHASE_SOUND, Sound.Emitter.self())
}

private fun String.wasSentFromTebex(): Boolean {
    val normalized = trim()

    return normalized.equals(TEBEX_SERVER_NAME, ignoreCase = true) ||
        normalized.substringAfterLast('@').equals(TEBEX_SERVER_NAME, ignoreCase = true)
}

private enum class PurchasedBenefit(
    val displayName: String,
) {
    PREMIUM("Premium-Zeit"),
    PRIORITY("Priority-Zeit"),
}

private fun Action.purchasedBenefit(): PurchasedBenefit? {
    val groupName = ADD_TEMP_PARENT_REGEX.find(description)?.groupValues?.getOrNull(1) ?: return null

    return when {
        groupName.equals(PREMIUM_GROUP, ignoreCase = true) -> PurchasedBenefit.PREMIUM
        groupName.equals(PRIORITY_GROUP, ignoreCase = true) -> PurchasedBenefit.PRIORITY
        else -> null
    }
}
