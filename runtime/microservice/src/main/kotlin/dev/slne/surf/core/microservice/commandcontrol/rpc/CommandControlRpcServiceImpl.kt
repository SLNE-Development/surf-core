package dev.slne.surf.core.microservice.commandcontrol.rpc

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.commandcontrol.CommandControlDefaults
import dev.slne.surf.core.core.common.commandcontrol.CommandGroup
import dev.slne.surf.core.core.common.commandcontrol.CommandGroups
import dev.slne.surf.core.core.common.commandcontrol.rpc.CommandControlRpcService
import dev.slne.surf.core.core.common.commandcontrol.rpc.LegacyCommandGroup
import dev.slne.surf.core.core.common.commandcontrol.rpc.LegacyMigrationResult
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.microservice.commandcontrol.repository.CommandControlRepository

object CommandControlRpcServiceImpl : CommandControlRpcService {
    private val log = logger()

    override suspend fun groupsFor(server: String, category: String): List<CommandGroup> =
        CommandControlRepository.groupsInScopes(ConfigIdentity(server, category).scopes.map { it.key })

    override suspend fun allGroups(): List<CommandGroup> = CommandControlRepository.all()

    override suspend fun setGroup(
        scope: String,
        name: String,
        permission: String,
        commands: List<String>,
        author: String,
    ): CommandGroup {
        requireScope(scope)
        requireName(name)
        val normalized = normalize(commands)
        require(permission.length <= 255 && permission.none(Char::isWhitespace)) { "Invalid permission '$permission'" }
        val group = CommandControlRepository.upsert(scope, name, permission, normalized, author.take(64))
        log.atInfo().log("%s set commandcontrol group %s in %s: %s %s", author, name, scope, permission, normalized)
        Changes.publish(ChangeTypes.commandControl(scope, listOf(name)))
        return group
    }

    override suspend fun deleteGroup(scope: String, name: String, author: String): Boolean {
        requireScope(scope)
        requireName(name)
        val existing = CommandControlRepository.find(scope, name) ?: return false
        if (scope == ConfigScope.Global.key && name in CommandControlDefaults.names) {
            // Deleting would let the next start seed it again: keep it, edited and empty.
            CommandControlRepository.upsert(scope, name, existing.permission, emptyList(), author.take(64))
        } else {
            CommandControlRepository.delete(scope, name)
        }
        log.atInfo().log("%s deleted commandcontrol group %s in %s", author, name, scope)
        Changes.publish(ChangeTypes.commandControl(scope, listOf(name)))
        return true
    }

    override suspend fun migrateLegacy(server: String, groups: List<LegacyCommandGroup>): LegacyMigrationResult {
        val serverScope = ConfigScope.Server(server).key
        val author = "migration:$server".take(64)
        val toGlobal = mutableListOf<String>()
        val toServer = mutableListOf<String>()
        val unchanged = mutableListOf<String>()

        for (legacy in groups) {
            val name = legacy.name.lowercase().replace(Regex("[^a-z0-9_-]"), "-").take(64)
            if (!CommandGroup.NAME_PATTERN.matches(name)) continue
            val commands = normalize(legacy.commands)
            val global = CommandControlRepository.find(ConfigScope.Global.key, name)
            when {
                global != null && global.permission == legacy.permission && global.commands == commands -> unchanged += name
                global == null || global.updatedBy == CommandGroup.DEFAULT_AUTHOR -> {
                    CommandControlRepository.upsert(ConfigScope.Global.key, name, legacy.permission, commands, author)
                    toGlobal += name
                }

                else -> {
                    CommandControlRepository.upsert(serverScope, name, legacy.permission, commands, author)
                    toServer += name
                }
            }
        }

        log.atInfo().log("Migrated the commandcontrol config of %s: global %s, server %s", server, toGlobal, toServer)
        if (toGlobal.isNotEmpty()) Changes.publish(ChangeTypes.commandControl(ConfigScope.Global.key, toGlobal))
        if (toServer.isNotEmpty()) Changes.publish(ChangeTypes.commandControl(serverScope, toServer))
        return LegacyMigrationResult(toGlobal, toServer, unchanged)
    }

    override suspend fun announceReload(author: String) {
        log.atInfo().log("%s reloaded the commandcontrol groups of every server", author)
        Changes.publish(ChangeTypes.commandControl(ConfigScope.Global.key))
    }

    private fun normalize(commands: List<String>): List<String> {
        val normalized = commands.map(CommandGroups::normalize).filter { it.isNotEmpty() }.distinct()
        normalized.forEach { require(CommandGroup.COMMAND_PATTERN.matches(it)) { "Invalid command '$it'" } }
        return normalized
    }

    private fun requireScope(scope: String) {
        requireNotNull(ConfigScope.parse(scope)) { "Invalid scope '$scope' (global, category:<c> or server:<s>)" }
    }

    private fun requireName(name: String) {
        require(CommandGroup.NAME_PATTERN.matches(name)) { "Invalid group name '$name'" }
    }
}
