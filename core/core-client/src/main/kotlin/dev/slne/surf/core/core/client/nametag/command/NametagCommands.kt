package dev.slne.surf.core.core.client.nametag.command

import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import kotlin.system.measureTimeMillis
import net.kyori.adventure.text.Component

/**
 * The nametag admin actions every platform runs.
 */
object NametagCommands {
    /**
     * Applies the nametag configuration from the config store again; a changed config re-renders
     * the nametags of every online player.
     */
    suspend fun reload(): Component {
        val millis = measureTimeMillis { ConfigStore.reloadFeature(NametagConfig.FEATURE) }
        return CommandMessages.configReloaded("nametag", millis)
    }
}
