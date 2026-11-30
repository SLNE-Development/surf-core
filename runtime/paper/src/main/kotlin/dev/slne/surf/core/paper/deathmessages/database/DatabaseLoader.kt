package dev.slne.surf.core.paper.deathmessages.database

import dev.slne.surf.core.paper.deathmessages.database.tables.DeathsTable
import dev.slne.surf.database.DatabaseApi
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.SchemaUtils
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.nio.file.Path

val databaseLoader = DatabaseLoader()

class DatabaseLoader {
    lateinit var databaseApi: DatabaseApi

    fun connect(dataPath: Path) {
        databaseApi = DatabaseApi.create(dataPath)
    }

    suspend fun createTables() {
        suspendTransaction {
            SchemaUtils.create(DeathsTable)
        }
    }

    fun disconnect() {
        databaseApi.shutdown()
    }
}