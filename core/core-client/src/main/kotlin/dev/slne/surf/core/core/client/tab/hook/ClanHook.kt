package dev.slne.surf.core.core.client.tab.hook

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.clan.ClanView
import dev.slne.surf.core.core.client.clan.onEveryClanChange
import dev.slne.surf.core.core.client.tab.service.TablistService
import java.util.*
import net.kyori.adventure.text.Component

object ClanHook {
    /**
     * The clan tag shown behind [playerUuid]'s name, or `null` when they are in no clan or their
     * clan's tag is not shown (too few active members and not whitelisted).
     */
    suspend fun getClanTag(playerUuid: UUID): Component? =
        SurfClanApi.findClanByPlayer(playerUuid)?.renderClanTag(Clan.TAB_TAG_REQUIRED_ACTIVE_MEMBERS)?.takeUnless { it == Component.empty() }

    fun createListeners() {
        onEveryClanChange(::updateMembers)
    }

    private fun updateMembers(clan: ClanView) {
        for (member in clan.members) {
            TablistService.updateEntry(member.uuid)
        }
    }
}
