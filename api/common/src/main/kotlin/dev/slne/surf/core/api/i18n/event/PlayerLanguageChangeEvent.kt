package dev.slne.surf.core.api.i18n.event

import dev.slne.surf.api.core.event.SurfSyncEvent
import java.util.*

/**
 * Fired after the language of surf-core's texts changed for the player identified by
 * [playerUuid], from [previousLanguage] to [newLanguage] (`de`, `en`): because they changed the
 * setting `language:override` (on any server) or, while it is `AUTO`, the language of their
 * client.
 *
 * Fired only on the proxy the player is connected to and on the server they are on, and only
 * when the language actually differs; joining a server or switching servers fires nothing.
 * When it is fired, `SurfTranslationsApi.language(playerUuid)` already answers [newLanguage], so
 * listeners can render their texts for the player again right away.
 *
 * On Paper it is fired on the player's entity thread, so listeners may touch the player. On
 * Minestom and Velocity it is fired on the thread that noticed the change.
 */
class PlayerLanguageChangeEvent(
    val playerUuid: UUID,
    val previousLanguage: String,
    val newLanguage: String,
) : SurfSyncEvent()
