package dev.slne.surf.core.microservice.chat.repository.functionality

import dev.slne.surf.core.core.common.chat.functionality.Functionalities
import dev.slne.surf.core.microservice.chat.table.FunctionalityTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insertIgnore
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.flow.toList

object FunctionalityRepository {
    suspend fun findByServerOrCreate(server: String): Functionalities = suspendTransaction {
        FunctionalityTable.insertIgnore {
            it[this.server] = server
            it[this.chatEnabled] = Functionalities.EMPTY.localChatEnabled
        }

        FunctionalityTable.selectAll()
            .where { FunctionalityTable.server eq server }
            .single()
            .let(::functionalitiesFromRow)
    }

    suspend fun updateOrCreate(server: String, functionalities: Functionalities) = suspendTransaction {
        // Conflicts on the unique server name, not on the generated id: without the key column the
        // upsert targets the primary key and fails with a unique violation for a known server.
        FunctionalityTable.upsert(FunctionalityTable.server) {
            it[this.server] = server
            it[this.chatEnabled] = functionalities.localChatEnabled
        }
        return@suspendTransaction true
    }

    suspend fun findAll(): Map<String, Functionalities> = suspendTransaction {
        FunctionalityTable.selectAll()
            .map { row -> row[FunctionalityTable.server] to functionalitiesFromRow(row) }
            .toList()
            .toMap()
    }

    private fun functionalitiesFromRow(row: ResultRow) = Functionalities(
        localChatEnabled = row[FunctionalityTable.chatEnabled]
    )
}