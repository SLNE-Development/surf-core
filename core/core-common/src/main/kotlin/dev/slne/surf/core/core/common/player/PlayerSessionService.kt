package dev.slne.surf.core.core.common.player

import dev.slne.surf.api.core.util.requiredService
import it.unimi.dsi.fastutil.objects.Object2IntMap
import java.util.*

private val service = requiredService<PlayerSessionService>()

/**
 * The sessions of the players online in the network (see [PlayerSession]), shared through Redis.
 * Reads are local and never suspend; writes wait until Redis acknowledged them.
 */
interface PlayerSessionService {
    /** Every online player's session. */
    val sessions: Collection<PlayerSession>

    fun find(uuid: UUID): PlayerSession?
    fun findByName(name: String): PlayerSession?

    /** [find], asking Redis instead of the local copy, for checks that must see the latest write. */
    suspend fun findRemote(uuid: UUID): PlayerSession?

    /**
     * Stores [session], replacing any session of the same player, in one atomic step.
     *
     * @return the session it replaced, or `null` if the player had none
     */
    suspend fun put(session: PlayerSession): PlayerSession?

    /**
     * Stores [session] only if Redis holds no session of the player.
     *
     * @return the session Redis already holds, or `null` if [session] was stored
     */
    suspend fun putIfAbsent(session: PlayerSession): PlayerSession?

    /** Replaces [expected] with [updated] only if [expected] is still stored. */
    suspend fun replace(expected: PlayerSession, updated: PlayerSession): Boolean

    /** Removes [session] only if it is still the stored session of its player. */
    suspend fun remove(session: PlayerSession): Boolean

    /** Number of online players per backend server. */
    fun countsByServer(): Object2IntMap<String>

    /** Number of online players per proxy. */
    fun countsByProxy(): Object2IntMap<String>

    companion object : PlayerSessionService by service {
        val INSTANCE get() = service
    }
}
