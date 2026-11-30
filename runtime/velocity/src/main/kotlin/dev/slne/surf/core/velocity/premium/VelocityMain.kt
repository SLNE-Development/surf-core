package dev.slne.surf.core.velocity.premium

import com.github.shynixn.mccoroutine.velocity.SuspendingPluginContainer
import com.google.inject.Inject
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.proxy.ProxyServer
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.core.velocity.premium.command.premiumCommand
import dev.slne.surf.core.velocity.premium.listener.PremiumPurchaseListener
import org.slf4j.Logger

class VelocityMain @Inject constructor(
    val proxy: ProxyServer,
    val logger: Logger,
    suspendingPluginContainer: SuspendingPluginContainer,
) {
    init {
        suspendingPluginContainer.initialize(this)
        instance = this
    }

    @Subscribe
    fun onProxyInitialize(event: ProxyInitializeEvent) {
        premiumCommand()

        PremiumPurchaseListener(
            LuckPermsAccess.luckperms.eventBus,
        )
    }

    companion object {
        lateinit var instance: VelocityMain
    }
}

val plugin get() = VelocityMain.instance
