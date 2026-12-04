package dev.slne.surf.core.microservice.transaction.db.account

import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.transaction.account.member.results.AccountMemberResult
import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import dev.slne.surf.core.microservice.transaction.db.transaction.table.TransactionTable
import dev.slne.surf.core.core.common.transaction.account.AccountImpl
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.*
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.*
import dev.slne.surf.core.microservice.transaction.db.ledgerTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.flow.singleOrNull
import kotlinx.coroutines.flow.toList
import java.util.*

class AccountRepositoryImpl : AccountRepository {

    override suspend fun findAccountByAccountId(
        accountId: UUID
    ): AccountImpl? = suspendTransaction {
        findAccountBy { AccountTable.accountId eq accountId }
    }

    override suspend fun findAccountByName(name: String): AccountImpl? = suspendTransaction {
        findAccountBy { AccountTable.name eq name }
    }

    private suspend inline fun findAccountBy(noinline predicate: () -> Op<Boolean>): AccountImpl? {
        val accountResult = AccountTable
            .leftJoin(AccountMemberTable, { AccountTable.id }, { AccountMemberTable.accountId })
            .select(
                AccountTable.ownerId,
                AccountTable.accountId,
                AccountTable.name,
                AccountTable.defaultAccount,
                AccountMemberTable.memberId
            )
            .where(predicate)
            .toList()

        if (accountResult.isEmpty()) return null

        return fromResultRowWithMembers(accountResult)
    }

    override suspend fun findAccountsByOwner(
        ownerUuid: UUID
    ): Set<AccountImpl> = suspendTransaction {
        val accountsResult = AccountTable
            .leftJoin(AccountMemberTable, { AccountTable.id }, { AccountMemberTable.accountId })
            .select(
                AccountTable.ownerId,
                AccountTable.accountId,
                AccountTable.name,
                AccountTable.defaultAccount,
                AccountMemberTable.memberId
            )
            .where { AccountTable.ownerId eq ownerUuid }
            .toList()

        fromMultiResultRowWithMembers(accountsResult)
    }

    override suspend fun existsByAccountName(name: String): Boolean = suspendTransaction {
        AccountTable.select(AccountTable.id)
            .where { AccountTable.name eq name }
            .limit(1)
            .singleOrNull() != null
    }

    override suspend fun createAccount(
        ownerId: UUID,
        name: String,
        defaultAccount: Boolean
    ): AccountImpl? = suspendTransaction {
        if (defaultAccount) {
            createAccount0(ownerId, name, true)
        } else {
            // ON CONFLICT DO NOTHING: a name taken meanwhile is a result, not an aborted transaction.
            AccountTable.insertReturning(ignoreErrors = true) {
                it[this.ownerId] = ownerId
                it[this.accountId] = UUID.randomUUID()
                it[this.name] = name
                it[this.defaultAccount] = false
            }.singleOrNull()?.let(::fromResultRow)
        }
    }

    private suspend fun createAccount0(
        ownerId: UUID,
        name: String,
        defaultAccount: Boolean
    ): AccountImpl {
        if (defaultAccount) {
            AccountTable.update({ AccountTable.ownerId eq ownerId }) {
                it[AccountTable.defaultAccount] = false
            }
        }

        return AccountTable.insertReturning {
            it[this.ownerId] = ownerId
            it[this.accountId] = UUID.randomUUID()
            it[this.name] = name
            it[this.defaultAccount] = defaultAccount
        }.single().let(::fromResultRow)
    }

    override suspend fun findOrCreateDefaultAccount(ownerId: UUID): AccountImpl {
        findDefaultAccount(ownerId)?.let { return it }

        return try {
            suspendTransaction { createAccount0(ownerId, ownerId.toString(), true) }
        } catch (cause: ExposedR2dbcException) {
            findDefaultAccount(ownerId) ?: throw cause
        }
    }

    override suspend fun findDefaultAccount(ownerId: UUID): AccountImpl? = suspendTransaction {
        findAccountBy {
            (AccountTable.ownerId eq ownerId) and (AccountTable.defaultAccount eq true)
        }
    }

    override suspend fun addMemberToAccount(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): Pair<AccountMemberResult, UUID?> = suspendTransaction {
        val (accountID, ownerId) = selectAccountIDAndOwnerIdFromAccountId(accountId)
            ?: return@suspendTransaction AccountMemberResult.ACCOUNT_NOT_FOUND to null
        if (executor != ownerId) return@suspendTransaction AccountMemberResult.NOT_OWNER to null

        val inserted = AccountMemberTable.insertIgnore {
            it[this.accountId] = accountID
            it[this.memberId] = target
        }

        if (inserted.insertedCount == 0) {
            return@suspendTransaction AccountMemberResult.NOTHING_CHANGED to null
        }

        AccountMemberResult.SUCCESS to ownerId
    }

    override suspend fun removeMemberFromAccount(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): Pair<AccountMemberResult, UUID?> = suspendTransaction {
        val (accountID, ownerId) = selectAccountIDAndOwnerIdFromAccountId(accountId)
            ?: return@suspendTransaction AccountMemberResult.ACCOUNT_NOT_FOUND to null
        if (executor != ownerId) return@suspendTransaction AccountMemberResult.NOT_OWNER to null

        val deleted = AccountMemberTable.deleteWhere {
            (AccountMemberTable.accountId eq accountID) and
                    (AccountMemberTable.memberId eq target)
        }

        if (deleted == 0) {
            return@suspendTransaction AccountMemberResult.NOTHING_CHANGED to null
        }

        AccountMemberResult.SUCCESS to ownerId
    }

    private suspend fun selectAccountIDAndOwnerIdFromAccountId(accountId: UUID): Pair<ULong, UUID>? =
        AccountTable
            .select(AccountTable.id, AccountTable.ownerId)
            .where { AccountTable.accountId eq accountId }
            .limit(1)
            .singleOrNull()
            ?.let { row -> row[AccountTable.id].value to row[AccountTable.ownerId] }

    override suspend fun deleteAccount(accountId: UUID): AccountDeleteResult = ledgerTransaction {
        // Locks the account so no booking can reference it between the check and the delete; a
        // bare DELETE of a referenced account would fail on the foreign key and abort the
        // transaction instead of returning a result.
        val account = AccountTable
            .select(AccountTable.id, AccountTable.defaultAccount)
            .where { AccountTable.accountId eq accountId }
            .limit(1)
            .forUpdate()
            .singleOrNull()
            ?: return@ledgerTransaction AccountDeleteResult.ACCOUNT_NOT_FOUND

        if (account[AccountTable.defaultAccount]) {
            return@ledgerTransaction AccountDeleteResult.DEFAULT_ACCOUNT_CANNOT_BE_DELETED
        }

        val id = account[AccountTable.id]
        val booked = TransactionTable
            .select(TransactionTable.id)
            .where { (TransactionTable.receiver eq id) or (TransactionTable.sender eq id) }
            .limit(1)
            .singleOrNull() != null
        if (booked) return@ledgerTransaction AccountDeleteResult.HAS_TRANSACTIONS

        AccountTable.deleteWhere { AccountTable.id eq id }
        AccountDeleteResult.SUCCESS
    }

    private fun fromResultRow(row: ResultRow, members: Set<UUID> = emptySet()): AccountImpl =
        AccountImpl(
            ownerUuid = row[AccountTable.ownerId],
            accountId = row[AccountTable.accountId],
            name = row[AccountTable.name],
            defaultAccount = row[AccountTable.defaultAccount],
            initialMembers = members
        )

    private fun fromResultRowWithMembers(rows: List<ResultRow>): AccountImpl {
        val accountRow = rows.first()
        val memberUuids = rows.mapNotNull { row ->
            row.getOrNull(AccountMemberTable.memberId)
        }.toSet()

        return AccountImpl(
            ownerUuid = accountRow[AccountTable.ownerId],
            accountId = accountRow[AccountTable.accountId],
            name = accountRow[AccountTable.name],
            defaultAccount = accountRow[AccountTable.defaultAccount],
            initialMembers = memberUuids
        )
    }

    private fun fromMultiResultRowWithMembers(rows: List<ResultRow>): Set<AccountImpl> {
        if (rows.isEmpty()) return emptySet()

        return rows
            .groupBy { it[AccountTable.accountId] }
            .values
            .mapTo(mutableObjectSetOf(), ::fromResultRowWithMembers)
    }
}