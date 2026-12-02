package dev.slne.surf.core.core.client.nametag.command

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import kotlin.system.measureTimeMillis
import net.kyori.adventure.text.Component

/**
 * The nametag admin actions every platform runs. Every answer is rendered in the sender's
 * language.
 */
object NametagCommands {
    /** The description of `/surfcore nametag reload` (a translation key). */
    const val RELOAD_DESCRIPTION = "nametag.admin.help.reload"

    /**
     * Applies the nametag configuration from the config store again; a changed config re-renders
     * the nametags of every online player. Answers in [language].
     */
    suspend fun reload(language: String): Component {
        var reloaded: Boolean
        val millis = measureTimeMillis { reloaded = ConfigStore.reloadFeature(NametagConfig.FEATURE) }
        return reloadMessage(reloaded, millis, language)
    }

    /** The answer in [language] to a reload that [reloaded] (or failed) after [millis]. */
    fun reloadMessage(reloaded: Boolean, millis: Long, language: String): Component =
        if (reloaded) {
            SurfTranslations.translate(language, "nametag.admin.reloaded", "millis" to millis)
        } else {
            SurfTranslations.translate(language, "nametag.admin.reload-failed")
        }
}
