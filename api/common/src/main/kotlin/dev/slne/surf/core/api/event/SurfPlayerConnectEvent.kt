package dev.slne.surf.core.api.event

import dev.slne.surf.core.api.player.SurfPlayer
import kotlinx.serialization.Serializable

/**
 * [player] joined the network (fired once per network join, on every server). The player's session
 * is already registered, so [SurfPlayer.isOnline] is `true` while handlers run.
 *
 * @property name the name the player joined with
 */
@Serializable
data class SurfPlayerConnectEvent(
    override val player: SurfPlayer,
    val name: String,
) : SurfPlayerEvent
