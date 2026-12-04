package dev.slne.surf.core.microservice.transaction.db.currency

import dev.slne.surf.core.core.common.transaction.currency.CurrencyCreateResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyDefaultResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyEnabledResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyImpl
import dev.slne.surf.core.core.common.transaction.currency.CurrencyTransferableResult
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.SortOrder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.*
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.singleOrNull
import kotlinx.coroutines.flow.toList


class CurrencyRepositoryImpl : CurrencyRepository {
    override fun findCurrencyIDByNameQuery(name: String): Query = CurrencyTable.select(CurrencyTable.id)
        .where { CurrencyTable.name eq name }
        .limit(1)

    override suspend fun findAllAndCreateDefaultCurrencyIfMissing() = suspendTransaction {
        val defaultExists = CurrencyTable
            .select(CurrencyTable.id)
            .where { CurrencyTable.defaultCurrency eq true }
            .limit(1)
            .singleOrNull() != null

        if (!defaultExists) {
            CurrencyTable.insertIgnore {
                insertCurrency(CurrencyImpl.DEFAULT, it)
            }
        }

        CurrencyTable
            .selectAll()
            .map(::fromResultRow)
            .toList()
    }

    /**
     * `INSERT ... ON CONFLICT DO NOTHING`: catching a unique violation inside the transaction would
     * leave PostgreSQL's transaction aborted, so its commit fails and the caller gets an exception
     * instead of [CurrencyCreateResult.ALREADY_EXISTS].
     */
    override suspend fun createCurrency(currency: CurrencyImpl): CurrencyCreateResult = suspendTransaction {
        val inserted = CurrencyTable.insertIgnore { insertCurrency(currency, it) }.insertedCount
        if (inserted == 0) CurrencyCreateResult.ALREADY_EXISTS else CurrencyCreateResult.SUCCESS
    }

    override suspend fun makeDefaultCurrency(currencyName: String): CurrencyDefaultResult = suspendTransaction {
        CurrencyTable
            .select(CurrencyTable.id)
            .orderBy(CurrencyTable.id, SortOrder.ASC)
            .forUpdate()
            .toList()

        val targetRow = CurrencyTable
            .select(CurrencyTable.id, CurrencyTable.defaultCurrency, CurrencyTable.enabled)
            .where { CurrencyTable.name eq currencyName }
            .limit(1)
            .forUpdate()
            .singleOrNull()
            ?: return@suspendTransaction CurrencyDefaultResult.NOT_FOUND

        if (targetRow[CurrencyTable.defaultCurrency]) {
            return@suspendTransaction CurrencyDefaultResult.SUCCESS
        }

        if (!targetRow[CurrencyTable.enabled]) {
            return@suspendTransaction CurrencyDefaultResult.DISABLED
        }

        CurrencyTable.update({ CurrencyTable.defaultCurrency eq true }) {
            it[defaultCurrency] = false
        }

        CurrencyTable.update({ CurrencyTable.id eq targetRow[CurrencyTable.id] }) {
            it[defaultCurrency] = true
        }

        CurrencyDefaultResult.SUCCESS
    }

    override suspend fun setCurrencyEnabled(
        currencyName: String,
        enabled: Boolean
    ): CurrencyEnabledResult = suspendTransaction {
        // Locks the row so a concurrent makeDefaultCurrency cannot interleave with the check.
        val targetRow = CurrencyTable
            .select(CurrencyTable.id, CurrencyTable.defaultCurrency)
            .where { CurrencyTable.name eq currencyName }
            .limit(1)
            .forUpdate()
            .singleOrNull()
            ?: return@suspendTransaction CurrencyEnabledResult.NOT_FOUND

        if (!enabled && targetRow[CurrencyTable.defaultCurrency]) {
            return@suspendTransaction CurrencyEnabledResult.IS_DEFAULT
        }

        CurrencyTable.update({ CurrencyTable.id eq targetRow[CurrencyTable.id] }) {
            it[CurrencyTable.enabled] = enabled
        }

        CurrencyEnabledResult.SUCCESS
    }

    override suspend fun setCurrencyTransferable(
        currencyName: String,
        transferable: Boolean
    ): CurrencyTransferableResult = suspendTransaction {
        val targetRow = CurrencyTable
            .select(CurrencyTable.id)
            .where { CurrencyTable.name eq currencyName }
            .limit(1)
            .forUpdate()
            .singleOrNull()
            ?: return@suspendTransaction CurrencyTransferableResult.NOT_FOUND

        CurrencyTable.update({ CurrencyTable.id eq targetRow[CurrencyTable.id] }) {
            it[CurrencyTable.transferable] = transferable
        }

        CurrencyTransferableResult.SUCCESS
    }

    override suspend fun isCurrencyEnabled(
        currencyName: String
    ): Boolean? = suspendTransaction(readOnly = true) {
        CurrencyTable
            .select(CurrencyTable.enabled)
            .where { CurrencyTable.name eq currencyName }
            .limit(1)
            .singleOrNull()
            ?.get(CurrencyTable.enabled)
    }

    private fun fromResultRow(row: ResultRow) = CurrencyImpl(
        name = row[CurrencyTable.name],
        symbol = row[CurrencyTable.symbol],
        displayName = row[CurrencyTable.displayName],
        symbolDisplay = row[CurrencyTable.symbolDisplay],
        scale = row[CurrencyTable.scale],
        defaultCurrency = row[CurrencyTable.defaultCurrency],
        minimumAmount = row[CurrencyTable.minimumAmount],
        enabled = row[CurrencyTable.enabled],
        transferable = row[CurrencyTable.transferable]
    )

    private fun CurrencyTable.insertCurrency(currency: CurrencyImpl, stm: UpdateBuilder<*>) {
        stm[name] = currency.name
        stm[symbol] = currency.symbol
        stm[displayName] = currency.displayName
        stm[symbolDisplay] = currency.symbolDisplay
        stm[scale] = currency.scale
        stm[defaultCurrency] = currency.defaultCurrency
        stm[minimumAmount] = currency.minimumAmount
        stm[enabled] = currency.enabled
        stm[transferable] = currency.transferable
    }
}