package dev.slne.surf.core.api.event

import dev.slne.surf.core.api.player.SurfPlayer
import kotlinx.serialization.Serializable

/**
 * [player] left the network (fired once per network leave, on every server). The session may
 * already be gone while handlers run, so the name the player had is part of the event.
 *
 * @property name the name the player was connected with
 * @property lastServer the backend server the player was on last, `null` if none
 */
@Serializable
data class SurfPlayerDisconnectEvent(
    override val player: SurfPlayer,
    val name: String,
    val lastServer: String? = null,
) : SurfPlayerEvent
