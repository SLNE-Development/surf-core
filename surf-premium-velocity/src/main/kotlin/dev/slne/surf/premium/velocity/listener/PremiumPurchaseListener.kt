package dev.slne.surf.premium.velocity.listener

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.premium.velocity.plugin
import net.luckperms.api.event.EventBus
import net.luckperms.api.event.node.NodeAddEvent
import net.luckperms.api.model.user.User
import net.luckperms.api.node.Node
import net.luckperms.api.node.NodeType

private const val TEBEX_SERVER_CONTEXT = "tebex"
private const val PREMIUM_GROUP = "premium"
private const val PRIORITY_GROUP = "priority"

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

        if (!inheritanceNode.wasAddedByTebex()) return
        if (!inheritanceNode.hasExpiry()) return

        val purchasedBenefit = inheritanceNode.purchasedBenefitName() ?: return

        player.sendText {
            success("Vielen Dank für deinen Einkauf! ")
            variableValue(purchasedBenefit)
            success(" wurde deinem Account gutgeschrieben. Viel Spaß!")
        }
    }
}

private fun Node.purchasedBenefitName() = when {
    groupName.equals(PREMIUM_GROUP, ignoreCase = true) -> "Premium-Zeit"
    groupName.equals(PRIORITY_GROUP, ignoreCase = true) -> "Priority Queue-Zeit"
    else -> null
}

private fun Node.wasAddedByTebex() = contexts.any { context ->
    context.key.equals("server", ignoreCase = true) &&
        context.value.equals(TEBEX_SERVER_CONTEXT, ignoreCase = true)
}
