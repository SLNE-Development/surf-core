package dev.slne.surf.core.api.nametag

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.nametag.nametag.NametagVisibility
import java.util.*

private val instance = requiredFeatureService<SurfNametagApi>("nametag")

interface SurfNametagApi {

    /**
     * Stops sending nametag teams for [playerUuid] until [allowNametagUpdates] is called, in both
     * directions: their nametag is not sent to anyone, and they are not sent anyone else's. Teams
     * already sent stay as they are, so another plugin can take over the player's teams meanwhile.
     * When the player leaves, their nametag teams are removed from every viewer anyway and the
     * prevention ends.
     */
    fun preventNametagUpdates(playerUuid: UUID)

    /**
     * Sends nametag teams for [playerUuid] again after [preventNametagUpdates] and catches up on
     * everything skipped meanwhile: their current nametag reaches every viewer, and they are sent
     * the nametag of every player on the server, including players who joined in between.
     */
    fun allowNametagUpdates(playerUuid: UUID)

    /**
     * Shows the nametag of [playerUuid] with [visibility] to every viewer, instead of the configured
     * visibility.
     *
     * Viewers who already see the nametag are updated right away. The override lasts until
     * [resetNametagVisibility] or until the player leaves the server.
     */
    fun setNametagVisibility(playerUuid: UUID, visibility: NametagVisibility)

    /**
     * Returns the nametag of [playerUuid] to the configured visibility and updates every viewer.
     *
     * Does nothing when no override is set.
     */
    fun resetNametagVisibility(playerUuid: UUID)

    companion object : SurfNametagApi by instance {
        val INSTANCE: SurfNametagApi get() = instance
    }
}
