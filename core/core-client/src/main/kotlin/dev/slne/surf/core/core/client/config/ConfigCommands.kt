package dev.slne.surf.core.core.client.config

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.notice
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.config.ConfigTree
import dev.slne.surf.core.core.common.config.FEATURE_SWITCHES
import dev.slne.surf.core.core.common.permission.CorePermissions
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * `/surfcore config get|set|reset|export|import <feature> …`, the same on every platform.
 *
 * The platforms pass the feature and the rest of the command line ([arguments]); a trailing
 * `--server <s>` or `--category <c>` (or `--global`) picks the scope, default `global`.
 */
object ConfigCommands {
    const val FEATURE = "config"

    val GET = CorePermissions.Config.ADMIN_GET
    val SET = CorePermissions.Config.ADMIN_SET
    val RESET = CorePermissions.Config.ADMIN_RESET
    val EXPORT = CorePermissions.Config.ADMIN_EXPORT
    val IMPORT = CorePermissions.Config.ADMIN_IMPORT

    /** The features to suggest: every config registered on this server plus the switches. */
    fun features(): List<String> = (ConfigStore.features() + FEATURE_SWITCHES).sorted()

    /** The command line after the feature, split into words and the scope flag. */
    data class Arguments(val words: List<String>, val scope: ConfigScope, val rest: String)

    fun parse(arguments: String): Arguments {
        val tokens = arguments.trim().split(' ').filter { it.isNotEmpty() }.toMutableList()
        var scope: ConfigScope = ConfigScope.Global
        val flag = tokens.indexOfLast { it == "--server" || it == "--category" || it == "--global" }
        if (flag >= 0) {
            scope = when (tokens[flag]) {
                "--global" -> ConfigScope.Global.also { tokens.removeAt(flag) }
                else -> {
                    val name = tokens.getOrNull(flag + 1) ?: throw IllegalArgumentException("${tokens[flag]} braucht einen Namen")
                    val parsed = if (tokens[flag] == "--server") ConfigScope.Server(name) else ConfigScope.Category(name)
                    tokens.removeAt(flag + 1)
                    tokens.removeAt(flag)
                    parsed
                }
            }
        }
        return Arguments(tokens, scope, tokens.joinToString(" "))
    }

    /**
     * Parses a value typed in chat: valid JSON is taken as is (`5`, `true`, `"text"`,
     * `["a","b"]`), anything else is a string.
     */
    fun parseValue(text: String): JsonElement =
        runCatching { ConfigTree.parse(text) }.getOrNull() ?: JsonPrimitive(text)

    suspend fun get(feature: String, arguments: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(SCOPE_HELP)
        val path = args.words.firstOrNull()
        if (path != null && runCatching { ConfigTree.segments(path) }.isFailure) return failure("Ungültiger Pfad: $path")

        val effective = effectiveTree(feature)
        val value = if (path == null) effective else ConfigTree.get(effective, path)
        val entries = ConfigStore.rpcService.entriesOf(feature)
            .filter { path == null || it.key == path || it.key.startsWith("$path.") || path.startsWith("${it.key}.") }
            .sortedWith(compareBy({ ConfigScope.parse(it.scope)?.precedence ?: 9 }, { it.scope }, { it.key }))

        return reply(buildText {
            appendInfoPrefix()
            info("Konfiguration ")
            variableKey(feature + (path?.let { ".$it" } ?: ""))
            info(" auf ")
            variableValue(ConfigStore.identity.server)
            info(": ")
            variableValue(value?.toString()?.let(::shorten) ?: "(nicht gesetzt)")
            for (entry in entries.take(MAX_LISTED)) {
                appendNewline()
                appendInfoPrefix()
                spacer("${entry.scope} ")
                variableKey(entry.key)
                spacer(" = ")
                variableValue(shorten(entry.value))
                spacer(" (${entry.updatedBy})")
            }
            if (entries.size > MAX_LISTED) {
                appendNewline()
                appendInfoPrefix()
                info("… und ${entries.size - MAX_LISTED} weitere Einträge")
            }
        })
    }

    suspend fun set(feature: String, arguments: String, author: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(SCOPE_HELP)
        if (args.words.size < 2) return failure("Benutzung: set <feature> <pfad> <wert> [--server <s>|--category <c>]")
        val path = args.words.first()
        if (runCatching { ConfigTree.segments(path) }.isFailure) return failure("Ungültiger Pfad: $path")
        val value = parseValue(args.rest.substringAfter(' '))

        validateLocally(feature, path, value)?.let { return failure(it) }
        ConfigStore.rpcService.set(feature, args.scope.key, path, value.toString(), author)
        return reply(buildText {
            appendSuccessPrefix()
            variableKey("$feature.$path")
            success(" ist in ")
            variableValue(args.scope.key)
            success(" jetzt ")
            variableValue(shorten(value.toString()))
            success(".")
            if (feature == FEATURE_SWITCHES) success(" Wirkt nach einem Neustart der betroffenen Server.")
        })
    }

    suspend fun reset(feature: String, arguments: String, author: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(SCOPE_HELP)
        val path = args.words.firstOrNull() ?: return failure("Benutzung: reset <feature> <pfad> [--server <s>|--category <c>]")
        if (runCatching { ConfigTree.segments(path) }.isFailure) return failure("Ungültiger Pfad: $path")
        val default = if (args.scope == ConfigScope.Global) defaultOf(feature, path) else null
        val removed = ConfigStore.rpcService.reset(feature, args.scope.key, path, default?.toString(), author)
        return reply(buildText {
            appendSuccessPrefix()
            variableKey("$feature.$path")
            success(" wurde in ")
            variableValue(args.scope.key)
            success(" zurückgesetzt (")
            variableValue(removed.toString())
            success(" Einträge entfernt).")
        })
    }

    /** Writes the effective config of [feature] for the scope to `config-export/<feature>.yml`. */
    suspend fun export(feature: String, arguments: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(SCOPE_HELP)
        val tree = treeAt(feature, args.scope, ConfigStore.rpcService.entriesOf(feature))
        val file = exportFile(feature)
        file.parent.createDirectories()
        file.writeText(ConfigYaml.toYaml(tree))
        return reply(buildText {
            appendSuccessPrefix()
            success("Exportiert nach ")
            variableValue(file.toString())
            success(" (")
            variableValue(args.scope.key)
            success("). Bearbeite die Datei und lade sie mit ")
            variableKey("/surfcore config import $feature ${scopeFlag(args.scope)}".trim())
            success(".")
        })
    }

    /**
     * Reads `config-export/<feature>.yml` and sets every top-level key whose value differs from
     * the current effective value of the scope.
     */
    suspend fun import(feature: String, arguments: String, author: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(SCOPE_HELP)
        val file = exportFile(feature)
        if (!file.exists()) return failure("$file gibt es nicht. Erst exportieren.")
        val imported = try {
            ConfigYaml.fromYaml(file.readText())
        } catch (e: Exception) {
            return failure("$file ist kein gültiges YAML: ${e.message}")
        }
        val current = treeAt(feature, args.scope, ConfigStore.rpcService.entriesOf(feature))
        val changed = imported.filter { (key, value) -> current[key] != value }
        if (changed.isEmpty()) return notice("Nichts geändert.")
        for ((key, value) in changed) validateLocally(feature, key, value)?.let { return failure(it) }

        ConfigStore.rpcService.setAll(feature, args.scope.key, changed.mapValues { (_, v) -> v.toString() }, author)
        return reply(buildText {
            appendSuccessPrefix()
            success("Importiert in ")
            variableValue(args.scope.key)
            success(": ")
            variableValue(changed.keys.joinToString(", "))
        })
    }

    /** The effective config of [feature] on this server (defaults included when registered here). */
    private fun effectiveTree(feature: String): JsonObject {
        val configs = ConfigStore.configsOf(feature)
        val defaults = defaultsOf(feature)
        return if (configs.isEmpty()) {
            ConfigTree.resolve(feature, defaults, ConfigStore.entries, ConfigStore.identity.scopes)
        } else {
            configs.fold(JsonObject(emptyMap())) { tree, config ->
                val value: JsonElement = config.json
                if (config.section == null) ConfigTree.merge(tree, value) as JsonObject else ConfigTree.with(tree, config.section, value)
            }
        }
    }

    /** What a server in [scope] sees: defaults, then global, then (category or server). */
    private fun treeAt(feature: String, scope: ConfigScope, entries: List<ConfigEntry>): JsonObject {
        val identity = ConfigStore.identity
        val scopes = when (scope) {
            ConfigScope.Global -> listOf(ConfigScope.Global)
            is ConfigScope.Category -> listOf(ConfigScope.Global, scope)
            is ConfigScope.Server -> if (scope.name == identity.server) identity.scopes else listOf(ConfigScope.Global, scope)
        }
        return ConfigTree.resolve(feature, defaultsOf(feature), entries, scopes)
    }

    private fun defaultsOf(feature: String): JsonObject =
        ConfigStore.configsOf(feature).fold(JsonObject(emptyMap())) { tree, config -> ConfigTree.merge(tree, config.treeDefaults) as JsonObject }

    private fun defaultOf(feature: String, path: String): JsonElement? {
        val defaults = defaultsOf(feature)
        // Only top-level keys are seeded; a deeper path falls back to the seeded parent.
        return if ('.' in path) null else defaults[path]
    }

    /**
     * Checks [value] at [path] against the config class when [feature] is registered here, so a
     * typo does not reach every server. `null` when it fits (or cannot be checked here).
     */
    private fun validateLocally(feature: String, path: String, value: JsonElement): String? {
        if (feature == FEATURE_SWITCHES) {
            return if (value is JsonPrimitive && !value.isString && value.content in setOf("true", "false")) null
            else "Feature-Schalter sind true oder false."
        }
        for (config in ConfigStore.configsOf(feature)) {
            val section = config.section
            val inner = when {
                section == null -> path
                path == section -> ""
                path.startsWith("$section.") -> path.removePrefix("$section.")
                else -> continue
            }
            val candidate = if (inner.isEmpty()) {
                ConfigTree.merge(config.json, value as? JsonObject ?: return "$path muss ein Objekt sein.") as JsonObject
            } else {
                ConfigTree.with(config.json, inner, ConfigTree.merge(ConfigTree.get(config.json, inner), value))
            }
            try {
                config.codec.decode(candidate)
            } catch (e: Exception) {
                return "Der Wert passt nicht zu $feature.$path: ${e.message}"
            } finally {
                // Restore the effective-config file to the current value.
                runCatching { config.codec.decode(config.json) }
            }
        }
        return null
    }

    private fun parseOrFail(arguments: String): Arguments? = runCatching { parse(arguments) }.getOrNull()

    private fun exportFile(feature: String) = ConfigStore.dataDirectory.resolve("config-export").resolve("$feature.yml")

    private fun scopeFlag(scope: ConfigScope) = when (scope) {
        ConfigScope.Global -> ""
        is ConfigScope.Category -> "--category ${scope.name}"
        is ConfigScope.Server -> "--server ${scope.name}"
    }

    private fun shorten(text: String) = if (text.length > 120) text.take(117) + "..." else text

    private const val MAX_LISTED = 15
    private const val SCOPE_HELP = "Scope: --server <name>, --category <name> oder --global"
}
