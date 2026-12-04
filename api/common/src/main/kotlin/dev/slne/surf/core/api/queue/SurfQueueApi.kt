package dev.slne.surf.core.api.queue

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.SurfRegistration

private val instance = requiredFeatureService<SurfQueueApi>("queue")

/**
 * The queues of players waiting to join a server of the network.
 *
 * Every server has exactly one [SurfQueue]; it is created on first access.
 */
interface SurfQueueApi {

    /** The queue of players waiting to join the server named [serverName]. */
    fun queue(serverName: String): SurfQueue

    /** The queue of players waiting to join [server]. */
    fun queue(server: SurfServer): SurfQueue = queue(server.name)

    /**
     * Resolves how many players may currently be sent to a server. Game servers use it to decide
     * how many queued players to transfer; replace it with [replaceAvailableSlotsProvider].
     */
    val availableSlotsProvider: SurfQueueAvailableSlotsProvider

    /**
     * Makes [provider] the [availableSlotsProvider] of this server. Unregistering the returned
     * handle puts back the provider that was in use before, unless another plugin replaced
     * [provider] in the meantime (then only that later provider stays).
     */
    fun replaceAvailableSlotsProvider(provider: SurfQueueAvailableSlotsProvider): SurfRegistration

    companion object : SurfQueueApi by instance {
        val INSTANCE: SurfQueueApi get() = instance
    }
}
