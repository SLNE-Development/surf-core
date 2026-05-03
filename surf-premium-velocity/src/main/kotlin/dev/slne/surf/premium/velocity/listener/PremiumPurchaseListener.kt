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
import kotlin.time.Duration.Companion.seconds

private const val TEBEX_SERVER_CONTEXT = "tebex"
private const val PREMIUM_GROUP = "premium"

class PremiumPurchaseListener(
    eventBus: EventBus,
) {
    init {
        eventBus.subscribe(plugin, NodeAddEvent::class.java, ::onNodeAdd)
    }

    private fun onNodeAdd(event: NodeAddEvent) {
        val user = event.target as? User ?: return
        val inheritanceNode = event.node.takeIf { it.type == NodeType.INHERITANCE } ?: return

        if (!inheritanceNode.groupName.equals(PREMIUM_GROUP, ignoreCase = true)) return
        if (!inheritanceNode.wasAddedByTebex()) return
        if (!inheritanceNode.hasExpiry()) return

        val addedTime = inheritanceNode.expiryDuration.seconds
        val player = plugin.proxy.getPlayer(user.uniqueId).orElse(null) ?: return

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

private fun Node.wasAddedByTebex() = contexts.any { context ->
    context.key.equals("server", ignoreCase = true) &&
        context.value.equals(TEBEX_SERVER_CONTEXT, ignoreCase = true)
}
