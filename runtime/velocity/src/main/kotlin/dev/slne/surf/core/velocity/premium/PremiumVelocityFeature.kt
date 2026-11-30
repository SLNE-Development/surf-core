package dev.slne.surf.core.velocity.premium

import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.premium.command.premiumCommand
import dev.slne.surf.core.velocity.premium.listener.PremiumPurchaseListener

/**
 * The former surf-premium Velocity plugin: `/premium` and the Tebex purchase notice.
 */
object PremiumVelocityFeature : VelocityFeature {
    override val id = "premium"
    override val switchable = true

    override suspend fun onEnable() {
        premiumCommand()

        PremiumPurchaseListener(
            LuckPermsAccess.luckperms.eventBus,
        )
    }
}
