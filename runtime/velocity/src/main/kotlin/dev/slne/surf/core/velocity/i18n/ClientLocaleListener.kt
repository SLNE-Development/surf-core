package dev.slne.surf.core.velocity.i18n

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.player.PlayerSettingsChangedEvent
import dev.slne.surf.core.core.client.i18n.PlayerLanguageTracker

/** Tells [PlayerLanguageTracker] about the client locale whenever a client sends its settings. */
object ClientLocaleListener {
    /** Velocity stores the new settings before firing, so the effective locale is the new one. */
    @Subscribe
    fun onSettingsChanged(event: PlayerSettingsChangedEvent) {
        val player = event.player
        PlayerLanguageTracker.onClientLocaleChanged(player.uniqueId, player.effectiveLocale)
    }
}
