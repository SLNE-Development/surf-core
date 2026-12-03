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

/**
 * How a command names the player [uuid]: their [name], or the UUID when the name is unknown. The
 * friend commands accept both (see [matchPlayer]), so a button built from this always works.
 */
fun commandArgument(name: String?, uuid: UUID): String = name ?: uuid.toString()

/**
 * The player among [candidates] that [input] names: by UUID if [input] is one, otherwise by the
 * name [nameOf] resolves, regardless of case.
 */
suspend fun matchPlayer(candidates: Iterable<UUID>, input: String, nameOf: suspend (UUID) -> String?): UUID? {
    val uuid = runCatching { UUID.fromString(input) }.getOrNull()
    if (uuid != null) return candidates.firstOrNull { it == uuid }

    for (candidate in candidates) {
        if (nameOf(candidate).equals(input, ignoreCase = true)) return candidate
    }
    return null
}

/** The names of [players] for tab completion, the UUID for a player whose name is unknown. */
suspend fun commandArguments(players: Iterable<UUID>): List<String> =
    players.map { commandArgument(resolveUsername(it), it) }
