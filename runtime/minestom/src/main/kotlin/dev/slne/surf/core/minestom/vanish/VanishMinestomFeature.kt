package dev.slne.surf.core.minestom.vanish

import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.hook.subscribeToLuckPermsUserChanges

/**
 * Vanish on Minestom: players vanish on Paper (`/vanish`), the state is network-wide
 * ([dev.slne.surf.core.core.client.vanish.VanishedPlayers]) and this feature hides them here too,
 * from the world, the tab list and the nametags, see [MinestomVanishVisibility]. There is no
 * command to vanish on Minestom.
 */
object VanishMinestomFeature : MinestomFeature {
    override val id = "vanish"

    private var luckPermsSubscription: AutoCloseable? = null

    override suspend fun onEnable() {
        MinestomVanishVisibility.register(SurfCoreMinestomPlugin.eventNode)
        MinestomVanishVisibility.start()
        // A viewer's vanish priority comes from their permissions.
        luckPermsSubscription = subscribeToLuckPermsUserChanges { user ->
            MinestomVanishVisibility.refreshViewer(user.uniqueId)
        }
    }

    override suspend fun onDisable() {
        luckPermsSubscription?.close()
        luckPermsSubscription = null
        MinestomVanishVisibility.stop()
    }
}
