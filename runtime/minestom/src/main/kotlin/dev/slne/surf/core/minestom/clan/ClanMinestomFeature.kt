package dev.slne.surf.core.minestom.clan

import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.core.core.client.clan.ClanClient
import dev.slne.surf.core.core.client.clan.tagcolor.ClanTagColorEnforcer
import dev.slne.surf.core.minestom.MinestomPlayerFeature
import dev.slne.surf.core.minestom.clan.command.clanAdminActions
import dev.slne.surf.core.minestom.clan.command.registerClanCommands
import kotlinx.coroutines.launch
import net.minestom.server.entity.Player

object ClanMinestomFeature : MinestomPlayerFeature {
    override val id = "clan"

    override suspend fun onLoad() {
        ClanClient.load(dataDirectory)
    }

    override suspend fun onEnable() {
        registerClanCommands()
    }

    override fun adminActions() = clanAdminActions()

    /**
     * Checks the clan tag color of the joining player's clan against its owner's permissions.
     */
    override fun onPlayerJoin(player: Player) {
        val playerUuid = player.uuid

        minestomAsyncScope.launch {
            ClanTagColorEnforcer.enforceForClanOf(playerUuid)
        }
    }
}
