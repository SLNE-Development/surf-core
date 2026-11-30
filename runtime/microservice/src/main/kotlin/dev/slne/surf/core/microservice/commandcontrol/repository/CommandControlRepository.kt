package dev.slne.surf.core.microservice.commandcontrol.repository

import dev.slne.surf.core.core.common.commandcontrol.CommandGroup
import dev.slne.surf.core.microservice.commandcontrol.table.CommandControlGroupsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insertIgnore
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import java.time.Instant
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

object CommandControlRepository {
    private val t = CommandControlGroupsTable
    private val json = Json { ignoreUnknownKeys = true }
    private val commandsSerializer = ListSerializer(String.serializer())

    suspend fun groupsInScopes(scopes: Collection<String>): List<CommandGroup> = suspendTransaction {
        t.selectAll().where(t.scope inList scopes).map(::toGroup).toList()
    }

    suspend fun all(): List<CommandGroup> = suspendTransaction {
        t.selectAll().map(::toGroup).toList()
    }

    suspend fun find(scope: String, name: String): CommandGroup? = suspendTransaction {
        t.selectAll().where((t.scope eq scope) and (t.name eq name)).map(::toGroup).toList().firstOrNull()
    }

    /**
     * Inserts [defaults] that have no row in their scope yet and refreshes rows still authored
     * [CommandGroup.DEFAULT_AUTHOR] that differ; edited rows are never changed. Returns the
     * written names.
     */
    suspend fun seed(defaults: List<CommandGroup>): List<String> = suspendTransaction {
        val now = Instant.now()
        val changed = mutableListOf<String>()
        for (default in defaults) {
            val existing = t.selectAll()
                .where((t.scope eq default.scope) and (t.name eq default.name))
                .map(::toGroup)
                .toList()
                .firstOrNull()
            if (existing == null) {
                // insertIgnore: a second microservice instance may seed at the same time.
                val inserted = t.insertIgnore {
                    it[t.scope] = default.scope
                    it[t.name] = default.name
                    it[t.permission] = default.permission
                    it[t.commands] = encode(default.commands)
                    it[t.updatedAt] = now
                    it[t.updatedBy] = CommandGroup.DEFAULT_AUTHOR
                }.insertedCount > 0
                if (inserted) changed += default.name
            } else if (existing.updatedBy == CommandGroup.DEFAULT_AUTHOR &&
                (existing.permission != default.permission || existing.commands != default.commands)
            ) {
                t.update({
                    (t.scope eq default.scope) and (t.name eq default.name) and (t.updatedBy eq CommandGroup.DEFAULT_AUTHOR)
                }) {
                    it[t.permission] = default.permission
                    it[t.commands] = encode(default.commands)
                    it[t.updatedAt] = now
                }
                changed += default.name
            }
        }
        changed
    }

    suspend fun upsert(scope: String, name: String, permission: String, commands: List<String>, author: String): CommandGroup =
        suspendTransaction {
            val now = Instant.now()
            t.upsert(t.scope, t.name) {
                it[t.scope] = scope
                it[t.name] = name
                it[t.permission] = permission
                it[t.commands] = encode(commands)
                it[t.updatedAt] = now
                it[t.updatedBy] = author
            }
            CommandGroup(scope, name, permission, commands, now.toEpochMilli(), author)
        }

    suspend fun delete(scope: String, name: String): Boolean = suspendTransaction {
        t.deleteWhere { (t.scope eq scope) and (t.name eq name) } > 0
    }

    private fun encode(commands: List<String>) = json.encodeToString(commandsSerializer, commands)

    private fun toGroup(row: ResultRow) = CommandGroup(
        scope = row[t.scope],
        name = row[t.name],
        permission = row[t.permission],
        commands = runCatching { json.decodeFromString(commandsSerializer, row[t.commands]) }.getOrDefault(emptyList()),
        updatedAt = row[t.updatedAt].toEpochMilli(),
        updatedBy = row[t.updatedBy],
    )
}
