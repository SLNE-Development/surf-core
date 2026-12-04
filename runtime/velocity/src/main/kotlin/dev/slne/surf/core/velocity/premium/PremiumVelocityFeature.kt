package dev.slne.surf.core.velocity.premium

import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.premium.command.premiumCommand
import dev.slne.surf.core.velocity.premium.config.PremiumConfigFile
import dev.slne.surf.core.velocity.premium.listener.PremiumPurchaseListener

/**
 * The former surf-premium Velocity plugin: `/premium` and the Tebex purchase notice. Shop link and
 * group names live in the config store (feature `premium`).
 */
object PremiumVelocityFeature : VelocityFeature {
    override val id = "premium"
    override val switchable = true

    override suspend fun onLoad() {
        PremiumConfigFile.init()
    }

    private var purchaseListener: PremiumPurchaseListener? = null

    override suspend fun onEnable() {
        premiumCommand()

        purchaseListener = PremiumPurchaseListener(LuckPermsAccess.luckperms.eventBus)
    }

    override suspend fun onDisable() {
        purchaseListener?.close()
        purchaseListener = null
    }
}
