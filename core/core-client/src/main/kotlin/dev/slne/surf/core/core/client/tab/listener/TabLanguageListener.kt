package dev.slne.surf.core.core.client.tab.listener

import dev.slne.surf.api.core.event.SurfEventHandler
import dev.slne.surf.core.api.i18n.event.PlayerLanguageChangeEvent
import dev.slne.surf.core.core.client.tab.service.TablistService

/**
 * Shows a player the header and footer of their new language.
 */
object TabLanguageListener {
    @SurfEventHandler
    fun onLanguageChange(event: PlayerLanguageChangeEvent) {
        TablistService.refreshHeaderFooter(event.playerUuid)
    }
}
