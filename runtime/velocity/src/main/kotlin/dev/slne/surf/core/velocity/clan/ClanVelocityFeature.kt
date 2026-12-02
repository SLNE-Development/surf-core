package dev.slne.surf.core.velocity.clan

import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.clan.ClanClient
import dev.slne.surf.core.velocity.SurfCoreVelocityPlugin
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.clan.command.clanAdminActions
import dev.slne.surf.core.velocity.clan.listener.ClanMessageListener
import dev.slne.surf.core.velocity.clan.listener.JoinInviteListener
import dev.slne.surf.core.velocity.plugin

/**
 * The clan feature of [SurfCoreVelocityPlugin] (formerly the `surf-clan-velocity` plugin). It also
 * delivers the clan messages of every server to the players on this proxy ([ClanMessageListener]).
 */
object ClanVelocityFeature : VelocityFeature {
    override val id = "clan"

    override suspend fun onLoad() {
        ClanClient.load(dataDirectory)
        SurfCoreClient.redisApi.subscribeToEvents(ClanMessageListener)
    }

    override suspend fun onEnable() {
        plugin.eventManager.register(plugin, JoinInviteListener)
    }

    override fun adminActions() = clanAdminActions()
}
