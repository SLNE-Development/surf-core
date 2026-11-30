package dev.slne.surf.core.core.common.clan.invite

import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.invite.ClanInviteView
import dev.slne.surf.core.core.common.clan.CoreClanApi

abstract class AbstractClanInviteView : ClanInviteView {
    abstract val clanID: ULong

    override suspend fun getClan(): Clan? {
        return CoreClanApi.findClanByID(clanID)
    }

    override suspend fun getClanOrThrow(): Clan {
        return getClan() ?: throw NoSuchElementException("Clan with ID $clanID does not exist")
    }
}