package dev.slne.surf.core.core.client.player

import dev.slne.surf.api.core.util.requiredService
import java.util.*
import net.kyori.adventure.audience.Audience

/**
 * The players connected to this process (server or proxy). Every platform contributes exactly one
 * implementation through `ServiceLoader`.
 */
interface LocalPlayers {
    /** The player identified by [uuid] if they are connected here, `null` otherwise. */
    fun audience(uuid: UUID): Audience?

    companion object {
        val INSTANCE get() = localPlayers
    }
}

private val localPlayers = requiredService<LocalPlayers>()
