package dev.slne.surf.core.core.client.minimap.command

import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
import dev.slne.surf.core.core.client.minimap.config.ReloadResult
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * The messages of a minimap reload in [language]: the shared reload message of every feature, plus how many options
 * of the map mods were not sent as configured; or the shared failure message.
 */
fun reloadResultMessages(result: ReloadResult, language: String): List<Component> = when (result) {
    is ReloadResult.Failed -> listOf(CommandMessages.configReloadFailed(CompanionConfigs.FEATURE, language = language))

    is ReloadResult.Reloaded -> {
        val reloaded = CommandMessages.configReloaded(CompanionConfigs.FEATURE, result.duration.inWholeMilliseconds, language)
        val warnings = result.globalSettings.warnings.size + result.profile.warnings.size +
            result.journeyMapProfile.warnings.size + result.voxelMapProfile.warnings.size

        if (warnings == 0) {
            listOf(reloaded)
        } else {
            listOf(reloaded, SurfTranslations.translate(language, "minimap.reload.warnings", "count" to warnings))
        }
    }
}

/**
 * Tells whoever ran the reload the outcome in their language, see [reloadResultMessages].
 */
fun Audience.sendReloadResult(result: ReloadResult) {
    reloadResultMessages(result, language()).forEach(::sendMessage)
}
