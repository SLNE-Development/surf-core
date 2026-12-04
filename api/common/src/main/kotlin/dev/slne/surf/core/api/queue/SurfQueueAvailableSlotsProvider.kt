package dev.slne.surf.core.api.queue

import dev.slne.surf.core.api.server.SurfServer

/**
 * Provides the number of currently available slots for a given [SurfServer].
 *
 * The provider in use is [SurfQueueApi.availableSlotsProvider]; replace it with
 * [SurfQueueApi.replaceAvailableSlotsProvider]. surf-core calls it from the queue's background
 * coroutine (never the main thread) each time it decides how many queued players to send to a
 * server; it may suspend but should answer quickly. An exception is logged by the queue.
 */
public fun interface SurfQueueAvailableSlotsProvider {

    /**
     * Returns the number of currently available slots on the given [server].
     *
     * @param server the server whose available slots should be resolved
     * @return the amount of free slots on the server
     */
    public suspend fun getAvailableSlots(server: SurfServer): Int
}
