package dev.slne.surf.core.velocity.settings

import dev.slne.surf.core.core.client.settings.loadSettings
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.command.settingsAdminActions
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.settings.listener.PlayerConnectionListener

/**
 * Player settings (formerly the `surf-settings-velocity` plugin). Loaded before the features that
 * read the settings of their players (after core, config, i18n and join).
 */
object SettingsVelocityFeature : VelocityFeature {
    override val id = "settings"

    override suspend fun onEnable() {
        loadSettings()

        plugin.eventManager.register(plugin, PlayerConnectionListener)
    }

    override fun adminActions() = settingsAdminActions()
}
