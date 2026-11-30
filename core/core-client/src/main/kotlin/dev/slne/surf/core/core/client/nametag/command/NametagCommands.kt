package dev.slne.surf.core.core.client.nametag.command

import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import kotlin.system.measureTimeMillis
import net.kyori.adventure.text.Component

/**
 * The nametag admin actions every platform runs.
 */
object NametagCommands {
    /** Reads the nametag configuration again; it applies to nametags updated from now on. */
    fun reload(): Component {
        val millis = measureTimeMillis { NametagConfig.reloadFromFile() }
        return CommandMessages.configReloaded("nametag", millis)
    }
}
