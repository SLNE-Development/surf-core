package dev.slne.surf.core.api.velocity.util

import com.velocitypowered.api.proxy.Player
import dev.slne.surf.api.velocity.SurfApiVelocity
import dev.slne.surf.core.api.player.SurfPlayer

/** This player's [SurfPlayer]; never throws. */
public val Player.surfPlayer: SurfPlayer get() = SurfPlayer(uniqueId)

/** Alias of [surfPlayer]. */
public fun Player.toSurfPlayer(): SurfPlayer = surfPlayer

/** The Velocity player of this [SurfPlayer] on this proxy, `null` if they are not connected here. */
public val SurfPlayer.velocityPlayer: Player?
    get() = SurfApiVelocity.INSTANCE.getPlayer(uuid) as? Player
