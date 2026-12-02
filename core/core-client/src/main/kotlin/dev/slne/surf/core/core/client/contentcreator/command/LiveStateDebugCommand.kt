package dev.slne.surf.core.core.client.contentcreator.command

import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * Backs the debug command that forces the live state of a content creator.
 */
object LiveStateDebugCommand {

    internal const val NOT_CONNECTED_KEY = "contentcreator.debug.not-connected"
    internal const val STATE_CHANGED_KEY = "contentcreator.debug.state-changed"

    /**
     * Forces the twitch state of the content creator behind [playerUuid] to [newState] and reports
     * the outcome to [audience], in its language.
     *
     * A player who is no cached creator yet has their Twitch link read again first ([loadCreator]),
     * since links are otherwise only read when joining: a link made while online works right away.
     */
    suspend fun setTwitchState(
        audience: Audience,
        playerUuid: UUID,
        newState: PlatformState,
        loadCreator: suspend (UUID) -> Unit = ContentCreatorService::cacheCreator,
    ) {
        if (ContentCreatorService.getContentCreator(playerUuid) == null) {
            loadCreator(playerUuid)
        }

        val updated = ContentCreatorService.updatePlatformState(
            playerUuid,
            PlatformType.TWITCH,
            newState
        )

        val language = audience.language()
        audience.sendMessage(
            if (updated) {
                stateChangedMessage(newState, language)
            } else {
                SurfTranslations.translate(language, NOT_CONNECTED_KEY)
            }
        )
    }

    internal fun stateChangedMessage(newState: PlatformState, language: String): Component =
        SurfTranslations.translate(language, STATE_CHANGED_KEY, "state" to newState.name)
}
