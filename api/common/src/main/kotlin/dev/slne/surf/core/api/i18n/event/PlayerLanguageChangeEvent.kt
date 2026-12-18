package dev.slne.surf.core.api.i18n.event

import dev.slne.surf.api.core.event.SurfSyncEvent
import dev.slne.surf.core.api.player.SurfPlayer
import java.util.*

/**
 * Fired after the language of surf-core's texts changed for [player] (identified by
 * [playerUuid]), from [previousLanguage] to [newLanguage] (`de`, `en`): because they changed the
 * setting `language:override` (on any server) or, while it is `AUTO`, the language of their
 * client.
 *
 * Fired only on the proxy the player is connected to and on the server they are on, and only
 * when the language actually differs; joining a server or switching servers fires nothing.
 * When it is fired, `SurfTranslationsApi.language(playerUuid)` already answers [newLanguage], so
 * listeners can render their texts for the player again right away.
 *
 * It is fired on the thread that noticed the change, not on a thread that owns the player:
 * listeners that touch the platform player switch to its thread themselves (on Paper its entity
 * thread).
 */
public class PlayerLanguageChangeEvent(
    public val playerUuid: UUID,
    public val previousLanguage: String,
    public val newLanguage: String,
) : SurfSyncEvent() {
    /** The player whose language changed. */
    public val player: SurfPlayer get() = SurfPlayer(playerUuid)
}
