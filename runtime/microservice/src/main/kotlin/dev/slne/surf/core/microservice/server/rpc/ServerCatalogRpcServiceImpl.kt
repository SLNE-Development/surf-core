package dev.slne.surf.core.microservice.server.rpc

import dev.slne.surf.core.core.common.server.rpc.ServerCatalogEntry
import dev.slne.surf.core.core.common.server.rpc.ServerCatalogRpcService
import dev.slne.surf.core.microservice.playtime.db.repository.PlaytimeServerKeys
import dev.slne.surf.core.microservice.server.table.ServerCatalogTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import java.time.OffsetDateTime
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

object ServerCatalogRpcServiceImpl : ServerCatalogRpcService {
    override suspend fun saveServer(
        name: String,
        displayName: String,
        category: String,
        proxy: Boolean,
    ): ServerCatalogEntry = suspendTransaction {
        val now = OffsetDateTime.now()
        val previousDisplayName = find(name)?.displayName
        val updated = ServerCatalogTable.update({ ServerCatalogTable.name eq name }) {
            it[this.displayName] = displayName
            it[this.category] = category
            it[this.proxy] = proxy
            it[lastSeen] = now
        }
        if (updated == 0) {
            ServerCatalogTable.insert {
                it[this.name] = name
                it[this.displayName] = displayName
                it[this.category] = category
                it[this.proxy] = proxy
                it[firstSeen] = now
                it[lastSeen] = now
            }
        }

        // Only on the first registration or a new display name, not on every 10-minute refresh:
        // the first mapping rewrites all legacy rows of the server. Same transaction as the
        // catalog row, so a failed mapping is retried with the next registration.
        if (!proxy && previousDisplayName != displayName) PlaytimeServerKeys.mapLegacy(name, displayName)

        find(name) ?: error("Server $name was not stored")
    }

    override suspend fun findServer(name: String): ServerCatalogEntry? = suspendTransaction { find(name) }

    override suspend fun findServers(): List<ServerCatalogEntry> = suspendTransaction {
        ServerCatalogTable.selectAll().map(::toEntry).toList()
    }

    private suspend fun find(name: String) =
        ServerCatalogTable.selectAll().where(ServerCatalogTable.name eq name).firstOrNull()?.let(::toEntry)

    private fun toEntry(row: ResultRow) = ServerCatalogEntry(
        name = row[ServerCatalogTable.name],
        displayName = row[ServerCatalogTable.displayName],
        category = row[ServerCatalogTable.category],
        proxy = row[ServerCatalogTable.proxy],
        firstSeen = row[ServerCatalogTable.firstSeen],
        lastSeen = row[ServerCatalogTable.lastSeen],
    )
}
