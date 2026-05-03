package dev.slne.surf.premium.velocity

import com.github.shynixn.mccoroutine.velocity.SuspendingPluginContainer
import com.google.inject.Inject
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.proxy.ProxyServer
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.premium.velocity.command.shopCommand
import dev.slne.surf.premium.velocity.listener.PremiumPurchaseListener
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
        shopCommand()

        PremiumPurchaseListener(
            LuckPermsAccess.luckperms.eventBus,
        )
    }

    companion object {
        lateinit var instance: VelocityMain
    }
}

val plugin get() = VelocityMain.instance
