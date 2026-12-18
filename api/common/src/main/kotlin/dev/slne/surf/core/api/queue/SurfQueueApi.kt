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
public interface SurfQueueApi {

    /** The queue of players waiting to join the server named [serverName]. */
    public fun queue(serverName: String): SurfQueue

    /** The queue of players waiting to join [server]. */
    public fun queue(server: SurfServer): SurfQueue = queue(server.name)

    /**
     * Resolves how many players may currently be sent to a server. Game servers use it to decide
     * how many queued players to transfer; replace it with [replaceAvailableSlotsProvider].
     */
    public val availableSlotsProvider: SurfQueueAvailableSlotsProvider

    /**
     * Makes [provider] the [availableSlotsProvider] of this server. Unregistering the returned
     * handle puts back the provider that was in use before, unless another plugin replaced
     * [provider] in the meantime (then only that later provider stays).
     */
    public fun replaceAvailableSlotsProvider(provider: SurfQueueAvailableSlotsProvider): SurfRegistration

    public companion object : SurfQueueApi by instance {
        public val INSTANCE: SurfQueueApi get() = instance
    }
}
