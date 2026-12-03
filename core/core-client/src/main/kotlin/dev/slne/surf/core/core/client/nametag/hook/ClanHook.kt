package dev.slne.surf.core.core.client.nametag.hook

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.core.client.clan.redis.ClanChanges
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.core.client.nametag.service.NametagService
import java.util.*
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component

object ClanHook {
    suspend fun getClanTag(playerUuid: UUID): Component =
        SurfClanApi.findClanByPlayer(playerUuid)?.renderClanTag(Clan.NAMETAG_TAG_REQUIRED_ACTIVE_MEMBERS) ?: Component.empty()

    /**
     * Re-renders the nametags of the players on this server whose clan changed, wherever the change
     * was made (see [ClanChanges]).
     */
    fun createListeners() {
        ClanChanges.onPlayersChanged(::updatePlayers)
    }

    private fun updatePlayers(players: Collection<UUID>) {
        NametagPlatform.launch {
            for (uuid in players) {
                val player = NametagPlatform.player(uuid) ?: continue
                launch { NametagService.handleDataUpdate(player) }
            }
        }
    }
}
