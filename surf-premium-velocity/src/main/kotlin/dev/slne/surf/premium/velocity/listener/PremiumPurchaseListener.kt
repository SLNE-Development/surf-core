package dev.slne.surf.premium.velocity.listener

import dev.slne.surf.api.core.messages.adventure.appendNewline
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.premium.velocity.plugin
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.format.TextDecoration
import net.luckperms.api.actionlog.Action
import net.luckperms.api.event.EventBus
import net.luckperms.api.event.log.LogNotifyEvent
import java.util.concurrent.ConcurrentHashMap

private const val TEBEX_SERVER_NAME = "tebex"
private const val PREMIUM_GROUP = "premium"
private const val PRIORITY_GROUP = "priority"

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

    init {
        eventBus.subscribe(plugin, LogNotifyEvent::class.java, ::onLogNotify)
    }

    private fun onLogNotify(event: LogNotifyEvent) {
        if (event.origin != LogNotifyEvent.Origin.REMOTE) return

        val entry = event.entry
        if (!entry.source.name.wasSentFromTebex()) return

        val purchasedBenefit = entry.purchasedBenefitName() ?: return
        val targetUniqueId = entry.target.uniqueId.orElse(null) ?: return
        val player = plugin.proxy.getPlayer(targetUniqueId).orElse(null) ?: return
        if (!entry.markHandled()) return


        player.sendText {
            appendNewline()
            appendSuccessPrefix()
            success("Vielen Dank für deine Unterstützung!", TextDecoration.BOLD)
            appendNewline()
            appendInfoPrefix()
            info("Die ")
            variableValue(purchasedBenefit)
            info(" wurde deinem Account gutgeschrieben")
            appendNewline()
        }
        player.playSound(PURCHASE_SOUND, Sound.Emitter.self())
    }

    private fun Action.markHandled(): Boolean {
        val now = System.currentTimeMillis()
        handledActions.entries.removeIf { (_, handledAt) -> now - handledAt > 60_000 }

        val key = listOf(
            timestamp.toEpochMilli().toString(),
            source.name,
            target.uniqueId.orElse(null)?.toString().orEmpty(),
            description,
        ).joinToString(":")

        return handledActions.putIfAbsent(key, now) == null
    }
}

private fun String.wasSentFromTebex(): Boolean {
    val normalized = trim()

    return normalized.equals(TEBEX_SERVER_NAME, ignoreCase = true) ||
        normalized.substringAfterLast('@').equals(TEBEX_SERVER_NAME, ignoreCase = true)
}

private fun Action.purchasedBenefitName(): String? {
    val groupName = ADD_TEMP_PARENT_REGEX.find(description)?.groupValues?.getOrNull(1) ?: return null

    return when {
        groupName.equals(PREMIUM_GROUP, ignoreCase = true) -> "Premium-Zeit"
        groupName.equals(PRIORITY_GROUP, ignoreCase = true) -> "Priority-Zeit"
        else -> null
    }
}
