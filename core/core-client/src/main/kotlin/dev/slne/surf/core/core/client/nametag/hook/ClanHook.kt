package dev.slne.surf.core.core.client.nametag.hook

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.clan.ClanView
import dev.slne.surf.core.core.client.clan.onEveryClanChange
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.core.client.nametag.service.NametagService
import java.util.*
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component

object ClanHook {
    suspend fun getClanTag(playerUuid: UUID): Component =
        SurfClanApi.findClanByPlayer(playerUuid)?.renderClanTag(Clan.NAMETAG_TAG_REQUIRED_ACTIVE_MEMBERS) ?: Component.empty()

    fun createListeners() {
        onEveryClanChange(::updateMembers)
    }

    private fun updateMembers(clan: ClanView) {
        NametagPlatform.launch {
            for (member in clan.members) {
                val player = NametagPlatform.player(member.uuid) ?: continue
                launch { NametagService.handleDataUpdate(player) }
            }
        }
    }
}
