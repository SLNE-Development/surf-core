package dev.slne.surf.core.microservice.clan.db.repository

import dev.slne.surf.core.api.clan.invite.ClanInviteResult
import dev.slne.surf.core.core.common.clan.invite.ClanInviteImpl
import dev.slne.surf.core.core.common.clan.rpc.ClanInviteAcceptance
import dev.slne.surf.core.microservice.chat.repository.ignore.IgnoreRepository
import dev.slne.surf.core.microservice.clan.db.table.ClanInvitesTable
import dev.slne.surf.core.microservice.clan.db.table.ClanMembersTable
import dev.slne.surf.core.microservice.clan.db.table.ClansTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inSubQuery
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.*
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.util.*
import kotlinx.coroutines.flow.*

object ClanInviteRepository {
    suspend fun fetchPendingInvites(clanID: ULong): Set<ClanInviteImpl> = suspendTransaction {
        ClanInvitesTable
            .selectAll()
            .where { ClanInvitesTable.clanId eq clanID }
            .map(::inviteFromRow)
            .toSet()
    }

    suspend fun getPendingInviteByPlayerAndClanName(
        invited: UUID,
        clanName: String
    ): ClanInviteImpl? = suspendTransaction {
        val clanIDSubQuery = ClansTable
            .select(ClansTable.id)
            .where { ClansTable.name eq clanName }

        ClanInvitesTable
            .selectAll()
            .where { ClanInvitesTable.invited eq invited and (ClanInvitesTable.clanId inSubQuery clanIDSubQuery) }
            .singleOrNull()
            ?.let(::inviteFromRow)
    }

    suspend fun getPendingInvitesByPlayer(invited: UUID): List<ClanInviteImpl> = suspendTransaction {
        ClanInvitesTable
            .selectAll()
            .where { ClanInvitesTable.invited eq invited }
            .map(::inviteFromRow)
            .toList()
    }

    suspend fun createInvite(
        clanID: ULong,
        invitee: UUID,
        invitedBy: UUID
    ): ClanInviteResult = suspendTransaction {
        // Whether the invitee accepts invites (setting `clan:invites`) is checked by the client.
        if (ClanMemberRepository.isInAnyClan(invitee)) return@suspendTransaction ClanInviteResult.AlreadyInClan

        // An invitee who ignores the inviter gets no invites from them. Answered like disabled
        // invites, so the inviter cannot tell that they are ignored (as for friend requests).
        if (IgnoreRepository.isIgnoring(invitee, invitedBy)) {
            return@suspendTransaction ClanInviteResult.InvitationsDisabled
        }

        // ON CONFLICT DO NOTHING rather than catching the constraint violation: PostgreSQL aborts the
        // whole transaction on a failed statement, so catching one and returning normally makes the
        // following COMMIT fail with PostgresqlRollbackException. No row back means the unique index
        // on (invited, clan_id) already had one.
        val row = ClanInvitesTable.insertReturning(ignoreErrors = true) {
            it[this.invited] = invitee
            it[this.invitedBy] = invitedBy
            it[this.clanId] = clanID
        }.singleOrNull() ?: return@suspendTransaction ClanInviteResult.AlreadyInvited

        ClanInviteResult.Success(inviteFromRow(row))
    }

    suspend fun deleteInvite(clanID: ULong, invitee: UUID): Boolean = suspendTransaction {
        ClanInvitesTable.deleteWhere {
            ClanInvitesTable.clanId eq clanID and (ClanInvitesTable.invited eq invitee)
        } > 0
    }

    /**
     * Makes [invitee] a member of the clan that invited them with [inviteID] and deletes the invite.
     *
     * The invite row is locked first (`SELECT … FOR UPDATE`), so a concurrent accept or revoke of the
     * same invite waits and then finds it gone. The membership is inserted with ON CONFLICT DO
     * NOTHING: when [invitee] joined another clan at the same moment, the unique index on the member
     * uuid answers [ClanInviteAcceptance.AlreadyInClan] instead of aborting the transaction, and the
     * invite is kept. Who added the member is taken from the invite row, not from the caller.
     */
    suspend fun acceptInvite(
        inviteID: ULong,
        invitee: UUID,
    ): ClanInviteAcceptance = suspendTransaction {
        if (ClanMemberRepository.isInAnyClan(invitee)) {
            return@suspendTransaction ClanInviteAcceptance.AlreadyInClan
        }

        val inviteRow = ClanInvitesTable
            .selectAll()
            .where { ClanInvitesTable.id eq inviteID and (ClanInvitesTable.invited eq invitee) }
            .forUpdate()
            .singleOrNull() ?: return@suspendTransaction ClanInviteAcceptance.InviteNotFound

        val clanId = inviteRow[ClanInvitesTable.clanId]
        ClanMembersTable.insertReturning(ignoreErrors = true) {
            it[uuid] = invitee
            it[addedBy] = inviteRow[ClanInvitesTable.invitedBy]
            it[this.clanId] = clanId
        }.singleOrNull() ?: return@suspendTransaction ClanInviteAcceptance.AlreadyInClan

        ClanInvitesTable.deleteWhere { ClanInvitesTable.id eq inviteID }

        val clan = ClanRepository.findClanByID(clanId.value) ?: error("Clan ${clanId.value} vanished while accepting an invite")
        ClanInviteAcceptance.Accepted(clan)
    }

    private fun inviteFromRow(row: ResultRow): ClanInviteImpl = ClanInviteImpl(
        id = row[ClanInvitesTable.id].value,
        clanID = row[ClanInvitesTable.clanId].value,
        invited = row[ClanInvitesTable.invited],
        invitedBy = row[ClanInvitesTable.invitedBy],
        createdAt = row[ClanInvitesTable.createdAt],
        updatedAt = row[ClanInvitesTable.updatedAt]
    )
}
