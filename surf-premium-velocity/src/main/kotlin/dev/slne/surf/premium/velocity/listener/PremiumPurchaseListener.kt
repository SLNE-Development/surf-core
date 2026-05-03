package dev.slne.surf.premium.velocity.listener

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.premium.velocity.plugin
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.luckperms.api.event.EventBus
import net.luckperms.api.event.node.NodeAddEvent
import net.luckperms.api.model.user.User
import net.luckperms.api.node.NodeType
import net.luckperms.api.node.types.InheritanceNode

private const val TEBEX_SERVER_CONTEXT = "tebex"
private const val PREMIUM_GROUP = "premium"
private const val PRIORITY_GROUP = "priority"

private val PURCHASE_SOUND = Sound.sound(
    Key.key("minecraft:entity.player.levelup"),
    Sound.Source.PLAYER,
    1.0f,
    1.2f,
)

class PremiumPurchaseListener(
    eventBus: EventBus,
) {
    init {
        eventBus.subscribe(plugin, NodeAddEvent::class.java, ::onNodeAdd)
    }

    private fun onNodeAdd(event: NodeAddEvent) {
        val user = event.target as? User ?: return
        val player = plugin.proxy.getPlayer(user.uniqueId).orElse(null) ?: return
        val inheritanceNode = NodeType.INHERITANCE.tryCast(event.node).orElse(null) ?: return

        if (!inheritanceNode.wasAddedByTebex()) return
        if (!inheritanceNode.hasExpiry()) return

        val purchasedBenefit = inheritanceNode.purchasedBenefitName() ?: return

        player.sendText {
            appendSuccessPrefix()
            success("Vielen Dank für deinen Einkauf! Die ")
            variableValue(purchasedBenefit)
            success(" wurde deinem Account gutgeschrieben. Viel Spaß!")
        }
        player.playSound(PURCHASE_SOUND)
    }
}

private fun InheritanceNode.purchasedBenefitName() = when {
    groupName.equals(PREMIUM_GROUP, ignoreCase = true) -> "Premium-Zeit"
    groupName.equals(PRIORITY_GROUP, ignoreCase = true) -> "Priority-Zeit"
    else -> null
}

private fun InheritanceNode.wasAddedByTebex() = contexts.any { context ->
    context.key.equals("server", ignoreCase = true) &&
        context.value.equals(TEBEX_SERVER_CONTEXT, ignoreCase = true)
}
