package dev.slne.surf.core.core.client.friends.util

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.player.SurfPlayer
import java.util.*
import net.kyori.adventure.text.Component

/**
 * The name of the player identified by [uuid], or `null` if it cannot be resolved.
 */
suspend fun resolveUsername(uuid: UUID): String? = SurfPlayer(uuid).lastKnownName()

/** [name] highlighted as a variable value, "unknown" if there is none: how friend messages name players. */
fun displayName(name: String?): Component = buildText {
    variableValue(name ?: "unknown")
}

/** The last known name of this player as [displayName], "unknown" if there is no player or name. */
suspend fun SurfPlayer?.displayName(): Component = displayName(this?.lastKnownName())
