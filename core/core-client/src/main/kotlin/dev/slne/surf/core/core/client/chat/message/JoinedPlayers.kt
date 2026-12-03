package dev.slne.surf.core.core.client.chat.message

import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * The players whose join the chat feature handled on this server, so a quit message (`[-] Name`)
 * is only sent for a player who joined. Minestom fires its disconnect event also for players who
 * leave or are kicked while still being configured, before they ever spawned. Thread-safe.
 */
class JoinedPlayers {
    private val players = ConcurrentHashMap.newKeySet<UUID>()

    /** Remembers that the player identified by [uuid] joined. */
    fun joined(uuid: UUID) {
        players.add(uuid)
    }

    /**
     * Forgets the player identified by [uuid]; whether they had joined, i.e. whether their quit
     * message is to be sent.
     */
    fun left(uuid: UUID): Boolean = players.remove(uuid)
}
