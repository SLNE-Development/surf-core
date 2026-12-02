package dev.slne.surf.core.core.client.tab.command

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.tab.config.TablistConfigFile
import dev.slne.surf.core.core.client.tab.service.TablistService
import kotlin.system.measureTimeMillis
import net.kyori.adventure.text.Component

/**
 * The tablist admin actions every platform runs. Every answer is rendered in the sender's
 * language.
 */
object TabCommands {
    /** The description of `/surfcore tab reload` (a translation key). */
    const val RELOAD_DESCRIPTION = "tab.admin.help.reload"

    /**
     * Loads the tablist configuration from the config store again and renders header, footer and
     * entries of everyone online again (also when the config did not change). Answers in
     * [language].
     */
    suspend fun reload(language: String): Component {
        var reloaded: Boolean
        val millis = measureTimeMillis {
            reloaded = ConfigStore.reloadFeature(TablistConfigFile.FEATURE)
            TablistService.reload()
        }
        return reloadMessage(reloaded, millis, language)
    }

    /** The answer in [language] to a reload that [reloaded] (or failed) after [millis]. */
    fun reloadMessage(reloaded: Boolean, millis: Long, language: String): Component =
        if (reloaded) {
            SurfTranslations.translate(language, "tab.admin.reloaded", "millis" to millis)
        } else {
            SurfTranslations.translate(language, "tab.admin.reload-failed")
        }
}
