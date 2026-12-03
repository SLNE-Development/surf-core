package dev.slne.surf.core.velocity.maintenance.listener

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyPingEvent
import com.velocitypowered.api.proxy.server.ServerPing
import dev.slne.surf.core.velocity.maintenance.MaintenanceService
import dev.slne.surf.core.velocity.maintenance.config.MaintenanceTexts
import dev.slne.surf.core.velocity.maintenance.config.maintenanceTexts
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer

object ProxyPingListener {
    private class Rendered(val texts: MaintenanceTexts, val motd: Component, val version: String)

    /** The texts rendered once per change of the config, not on every ping. */
    @Volatile
    private var rendered: Rendered? = null

    /** Runs last (Velocity calls higher priorities first), so the maintenance MOTD has the final word. */
    @Subscribe(priority = Short.MIN_VALUE)
    fun onProxyPing(event: ProxyPingEvent) {
        if (!MaintenanceService.globalEnabled) {
            return
        }

        val texts = render(maintenanceTexts)
        event.ping = event.ping.asBuilder()
            .description(texts.motd)
            .version(ServerPing.Version(1, texts.version))
            .build()
    }

    private fun render(texts: MaintenanceTexts): Rendered {
        rendered?.takeIf { it.texts == texts }?.let { return it }

        val miniMessage = MiniMessage.miniMessage()
        return Rendered(
            texts,
            miniMessage.deserialize(texts.maintenanceMotd),
            LegacyComponentSerializer.legacySection().serialize(miniMessage.deserialize(texts.versionMessage)),
        ).also { rendered = it }
    }
}
