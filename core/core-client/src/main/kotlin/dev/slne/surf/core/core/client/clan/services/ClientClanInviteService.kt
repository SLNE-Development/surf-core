package dev.slne.surf.core.core.client.clan.services

import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.invite.ClanInviteAcceptResult
import dev.slne.surf.core.api.clan.invite.ClanInviteResult
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.clan.redis.ClanChanges
import dev.slne.surf.core.core.client.clan.rpc.clanInviteRpcService
import dev.slne.surf.core.core.common.clan.invite.ClanInviteImpl
import dev.slne.surf.core.core.common.clan.rpc.ClanInviteAcceptance
import java.util.*

/**
 * Clan invites as seen by a client, loaded from the microservice.
 */
object ClientClanInviteService {
    suspend fun fetchPendingInvites(clanID: ULong): Set<ClanInviteImpl> {
        return clanInviteRpcService.findPendingInvitesOfClan(clanID)
    }

    suspend fun getPendingInviteByPlayerAndClanName(
        invited: UUID,
        clanName: String
    ): ClanInvite? {
        return clanInviteRpcService.findPendingInvite(invited, clanName)
    }

    suspend fun getPendingInvitesByPlayer(invited: UUID): List<ClanInvite> {
        return clanInviteRpcService.findPendingInvitesOfPlayer(invited)
    }

    /**
     * Invites [invitee], unless they turned off the setting [SettingKeys.CLAN_INVITES]
     * ([ClanInviteResult.InvitationsDisabled]); read for offline players too.
     */
    suspend fun createInvite(
        clanID: ULong,
        invitee: UUID,
        invitedBy: UUID
    ): ClanInviteResult {
        if (!SurfSettingsApi.getCachedValueOrLoad(invitee, SettingKeys.CLAN_INVITES)) {
            return ClanInviteResult.InvitationsDisabled
        }

        return clanInviteRpcService.createInvite(clanID, invitee, invitedBy)
    }

    suspend fun deleteInvite(clanID: ULong, invitee: UUID): Boolean {
        return clanInviteRpcService.deleteInvite(clanID, invitee)
    }

    suspend fun revokeInvite(invite: ClanInviteImpl): Boolean {
        return deleteInvite(invite.clanID, invite.invited)
    }

    /** Accepts [invite]. */
    suspend fun acceptInvite(invite: ClanInviteImpl): ClanInviteAcceptResult {
        return when (val acceptance = clanInviteRpcService.acceptInvite(invite.id, invite.invited)) {
            is ClanInviteAcceptance.Accepted -> {
                ClientClanService.invalidateCachedClanByID(invite.clanID)
                ClientClanService.invalidateCachedClanByMember(invite.invited)
                ClanChanges.publish(acceptance.clan.members.map { it.uuid } + invite.invited)
                ClientClanService.callClanMemberUpdatedListeners(acceptance.clan, invite.invited, true)
                ClanInviteAcceptResult.Accepted(acceptance.clan)
            }

            ClanInviteAcceptance.AlreadyInClan -> ClanInviteAcceptResult.AlreadyInClan
            ClanInviteAcceptance.InviteNotFound -> ClanInviteAcceptResult.InviteNotFound
        }
    }
}
