package dev.slne.surf.core.api.vanish

import dev.slne.surf.core.api.feature.requiredFeatureService
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*

private val instance = requiredFeatureService<SurfVanishApi>("vanish")

/**
 * Who is vanished. Readable on every platform (Paper, Minestom, Velocity): the state is network-wide.
 * Players vanish only on Paper. Whether a given viewer may see a vanished player is decided by
 * [dev.slne.surf.core.api.SurfCoreApi.canSee].
 */
public interface SurfVanishApi {

    /**
     * Whether the player identified by [uuid] is currently vanished anywhere in the network.
     */
    public fun isVanished(uuid: UUID): Boolean

    /**
     * The UUIDs of all vanished players in the network, including players on other servers.
     */
    public fun vanishedPlayers(): ObjectSet<UUID>

    /**
     * The UUIDs of all vanished players that are online on this server (on a proxy: connected
     * through it).
     */
    public fun onlineVanishedPlayers(): ObjectSet<UUID>

    public companion object : SurfVanishApi by instance {
        public val INSTANCE: SurfVanishApi get() = instance
    }
}
