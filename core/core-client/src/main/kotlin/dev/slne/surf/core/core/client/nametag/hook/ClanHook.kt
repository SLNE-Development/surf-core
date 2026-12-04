package dev.slne.surf.core.core.client.nametag.hook

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.core.client.clan.onEveryClanChange
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.core.client.nametag.service.NametagService
import java.util.*
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component

object ClanHook {
    suspend fun getClanTag(playerUuid: UUID): Component =
        SurfClanApi.findClanByPlayer(playerUuid)?.renderClanTag(1) ?: Component.empty()

    fun createListeners() {
        onEveryClanChange(::updateMembers)
    }

    /** Re-renders the nametags of [players], so a removed member also loses the clan tag. */
    private fun updateMembers(players: Set<UUID>) {
        NametagPlatform.launch {
            for (uuid in players) {
                val player = NametagPlatform.player(uuid) ?: continue
                launch { NametagService.handleDataUpdate(player) }
            }
        }
    }
}
