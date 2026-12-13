package dev.slne.surf.core.paper.settings

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.inventory.framework.register
import dev.slne.surf.core.core.client.settings.loadSettings
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.settings.command.languageCommand
import dev.slne.surf.core.paper.settings.command.settingsAdminActions
import dev.slne.surf.core.paper.settings.command.settingsCommand
import dev.slne.surf.core.paper.settings.listener.PlayerConnectionListener
import dev.slne.surf.core.paper.settings.menu.settingsCategoryView
import dev.slne.surf.core.paper.settings.menu.settingsView

/**
 * Player settings (formerly the `surf-settings-paper` plugin). Loaded first, since the other
 * features read the settings of their players.
 */
object PaperSettingsFeature : PaperFeature {
    override val name = "settings"

    override suspend fun onLoad() {
        settingsView.register()
        settingsCategoryView.register()
    }

    override suspend fun onEnable() {
        loadSettings()

        PlayerConnectionListener.register()
        settingsCommand()
        languageCommand()
    }

    override fun adminActions() = settingsAdminActions()
}
