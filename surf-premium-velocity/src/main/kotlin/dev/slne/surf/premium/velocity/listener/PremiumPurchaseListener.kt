package dev.slne.surf.premium.velocity.listener

import dev.slne.surf.api.core.messages.Colors.Companion.SPACER
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.premium.velocity.plugin
import net.kyori.adventure.text.Component
import net.luckperms.api.event.EventBus
import net.luckperms.api.event.node.NodeAddEvent
import net.luckperms.api.model.user.User
import net.luckperms.api.node.Node
import net.luckperms.api.node.NodeType
import kotlin.math.absoluteValue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

private const val TEBEX_SERVER_CONTEXT = "tebex"
private const val PREMIUM_GROUP = "premium"
private val PACKAGE_DURATIONS = listOf(30.days, 60.days, 180.days)
private val PACKAGE_DETECTION_TOLERANCE = 5.days

class PremiumPurchaseListener(
    eventBus: EventBus,
) {
    init {
        eventBus.subscribe(plugin, NodeAddEvent::class.java, ::onNodeAdd)
    }

    private fun onNodeAdd(event: NodeAddEvent) {
        val user = event.target as? User ?: return
        val player = plugin.proxy.getPlayer(user.uniqueId).orElse(null) ?: return
        val inheritanceNode = event.node.takeIf { it.type == NodeType.INHERITANCE } ?: return

        if (!inheritanceNode.groupName.equals(PREMIUM_GROUP, ignoreCase = true)) return
        if (!inheritanceNode.wasAddedByTebex()) return
        if (!inheritanceNode.hasExpiry()) return

        val addedTime = inheritanceNode.detectPackageDuration() ?: return

        player.sendText {
            success("Vielen Dank für deinen Einkauf! ")
            append(
                CommonComponents.formatTime(
                    time = addedTime,
                    showSeconds = false,
                    shortForms = false,
                    separator = Component.text(" ", SPACER),
                )
            )
            success(" wurden deiner Premium-Zeit hinzugefügt. Viel Spaß!")
        }
    }
}

private fun Node.detectPackageDuration(): Duration? {
    val expiryDuration = expiryDuration.days

    return PACKAGE_DURATIONS.minByOrNull { packageDuration ->
        (packageDuration - expiryDuration).absoluteValue
    }?.takeIf { packageDuration ->
        (packageDuration - expiryDuration).absoluteValue <= PACKAGE_DETECTION_TOLERANCE
    }
}

private fun Node.wasAddedByTebex() = contexts.any { context ->
    context.key.equals("server", ignoreCase = true) &&
        context.value.equals(TEBEX_SERVER_CONTEXT, ignoreCase = true)
}
