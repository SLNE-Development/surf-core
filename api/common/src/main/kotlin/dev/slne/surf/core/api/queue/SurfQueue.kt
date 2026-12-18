package dev.slne.surf.core.api.queue

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.SurfServer
import it.unimi.dsi.fastutil.objects.Object2IntMap
import it.unimi.dsi.fastutil.objects.ObjectList
import java.util.*

/**
 * Public API interface for a server-specific player queue.
 *
 * Each instance represents the queue for a single target server, identified by [serverName].
 * Obtain one through [SurfQueueApi.queue].
 * All queue operations are suspend functions and safe to call from any coroutine context.
 */
public interface SurfQueue {

    /** The name of the target server this queue belongs to. */
    public val serverName: String

    /**
     * Returns the [SurfServer] instance for this queue's target server.
     */
    public fun server(): SurfServer? = SurfCoreApi.server(serverName)

    /**
     * Enqueues [uuid] using the priority resolved from LuckPerms.
     *
     * @return `true` if the player was newly added, `false` if already queued.
     */
    public suspend fun enqueue(uuid: UUID): Boolean

    /**
     * Enqueues [uuid] with an explicit [priority].
     * Priorities above the maximum representable value are capped automatically.
     *
     * @return `true` if the player was newly added, `false` if already queued.
     */
    public suspend fun enqueue(uuid: UUID, priority: Int): Boolean

    /**
     * Removes [uuid] from the queue.
     *
     * @return `true` if the player was removed, `false` if they were not queued.
     */
    public suspend fun dequeue(uuid: UUID): Boolean

    /**
     * Returns `true` if [uuid] is currently in the queue.
     */
    public suspend fun isQueued(uuid: UUID): Boolean

    /**
     * Returns the 1-based position of [uuid] in the queue (1 = next to be sent), or `null` if not
     * queued. Since 3.4; older versions returned the 0-based Redis rank.
     */
    public suspend fun getPosition(uuid: UUID): Int?

    /**
     * Returns the total number of players currently in the queue.
     */
    public suspend fun size(): Int

    /**
     * Returns `true` if the queue is paused. A paused queue stops processing transfers.
     */
    public suspend fun isPaused(): Boolean

    /** Pauses the queue. */
    public suspend fun pause()

    /** Resumes the queue. */
    public suspend fun resume()

    /**
     * Returns all queued UUIDs together with their 1-based position.
     *
     * @deprecated Use [getAllUuidsOrderedByPosition] for better performance.
     */
    @Deprecated(
        "Use getAllUuidsOrderedByPosition for better performance",
        ReplaceWith("getAllUuidsOrderedByPosition()")
    )
    public suspend fun getAllUuidsWithPosition(): ObjectList<Object2IntMap.Entry<UUID>>

    /**
     * Returns all queued UUIDs in ascending position order (position 1 first).
     */
    public suspend fun getAllUuidsOrderedByPosition(): ObjectList<UUID>
}
