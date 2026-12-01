package dev.slne.surf.core.core.client.contentcreator.command

import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.contentcreator.config.reloadContentCreatorConfig
import kotlin.system.measureTimeMillis
import net.kyori.adventure.text.Component

/**
 * The parts of `/surfcore contentcreator` every platform shares.
 */
object ContentCreatorAdminCommands {
    const val RELOAD_DESCRIPTION = "contentcreator.admin.help.reload"
    const val DEBUG_DESCRIPTION = "contentcreator.admin.help.debug"
    const val DEBUG_ARGUMENTS = "<live|offline>"

    private const val FEATURE = "contentcreator"

    /**
     * Reloads the configuration and returns the outcome in [language]; when the microservice
     * cannot be reached the current configuration stays and the failure message is returned.
     */
    suspend fun reload(language: String): Component {
        var reloaded = false
        val millis = measureTimeMillis { reloaded = reloadContentCreatorConfig() }

        return if (reloaded) {
            CommandMessages.configReloaded(FEATURE, millis, language)
        } else {
            CommandMessages.configReloadFailed(FEATURE, language = language)
        }
    }
}
