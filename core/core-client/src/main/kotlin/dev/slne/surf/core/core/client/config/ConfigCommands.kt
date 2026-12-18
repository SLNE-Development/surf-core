package dev.slne.surf.core.core.client.config

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.i18n.SurfTranslations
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
import net.kyori.adventure.text.Component

/**
 * `/surfcore config get|set|reset|export|import <feature> …`, the same on every platform.
 *
 * The platforms pass the sender's language, the feature and the rest of the command line
 * ([arguments]); a trailing `--server <s>` or `--category <c>` (or `--global`) picks the scope,
 * default `global`. Texts: `i18n/config/de.yml` and `en.yml` (keys `config.…`).
 */
object ConfigCommands {
    const val FEATURE = "config"

    /** Help keys of the admin actions (`/surfcore config <action>`). */
    const val HELP_GET = "config.admin.help.get"
    const val HELP_SET = "config.admin.help.set"
    const val HELP_RESET = "config.admin.help.reset"
    const val HELP_EXPORT = "config.admin.help.export"
    const val HELP_IMPORT = "config.admin.help.import"

    val GET = CorePermissions.Config.ADMIN_GET
    val SET = CorePermissions.Config.ADMIN_SET
    val RESET = CorePermissions.Config.ADMIN_RESET
    val EXPORT = CorePermissions.Config.ADMIN_EXPORT
    val IMPORT = CorePermissions.Config.ADMIN_IMPORT

    /** The features to suggest: every config registered on this server plus the switches. */
    fun features(): List<String> = (ConfigStore.features() + FEATURE_SWITCHES).sorted()

    /**
     * The command line after the feature: its [words] without the scope flag, the [scope], and
     * [rest], the line without the flag exactly as typed (inner whitespace kept).
     */
    data class Arguments(
        val words: List<String>,
        val scope: ConfigScope,
        val rest: String,
        /** Whether the line ended in a scope flag (as opposed to the default global scope). */
        val scopeGiven: Boolean = false,
    ) {
        /** The text after [path] (the first word) as typed, e.g. a value with several spaces. */
        fun valueAfter(path: String): String = rest.removePrefix(path).removePrefix(" ")
    }

    /**
     * Splits [arguments]. The scope flag is only read at the very end of the line (`--global`, or
     * `--server <s>` / `--category <c>`), so a value that contains such a word stays intact.
     */
    fun parse(arguments: String): Arguments {
        var line = arguments.trim()
        val tokens = line.split(' ').filter { it.isNotEmpty() }
        val last = tokens.lastOrNull()
        val beforeLast = tokens.getOrNull(tokens.size - 2)
        var scope: ConfigScope = ConfigScope.Global
        var scopeGiven = true
        when {
            last == "--global" -> line = line.removeSuffix(last)
            beforeLast == "--server" || beforeLast == "--category" -> {
                scope = if (beforeLast == "--server") ConfigScope.Server(last!!) else ConfigScope.Category(last!!)
                line = line.removeSuffix(last).trimEnd().removeSuffix(beforeLast)
            }
            last == "--server" || last == "--category" -> throw IllegalArgumentException("$last needs a name")
            else -> scopeGiven = false
        }
        line = line.trimEnd()
        return Arguments(line.split(' ').filter { it.isNotEmpty() }, scope, line, scopeGiven)
    }

    /**
     * Parses a value typed in chat: valid JSON is taken as is (`5`, `true`, `"text"`,
     * `["a","b"]`), anything else is a string.
     */
    fun parseValue(text: String): JsonElement =
        runCatching { ConfigTree.parse(text) }.getOrNull() ?: JsonPrimitive(text)

    suspend fun get(language: String, feature: String, arguments: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(language, "config.argument.scope-help")
        val path = args.words.firstOrNull()
        if (path != null && !isValidPath(path)) return invalidPath(language, path)
        if (FileConfigs.manages(feature, path)) return inFile(language, feature, path)

        val effective = effectiveTree(feature)
        val value = if (path == null) effective else ConfigTree.get(effective, path)
        val entries = ConfigStore.rpcService.entriesOf(feature)
            .filterNot { FileConfigs.manages(feature, it.key) }
            .filter { path == null || it.key == path || it.key.startsWith("$path.") || path.startsWith("${it.key}.") }
            .sortedWith(compareBy({ ConfigScope.parse(it.scope)?.precedence ?: 9 }, { it.scope }, { it.key }))

        return reply(buildText {
            append(
                SurfTranslations.translate(
                    language, "config.get.value",
                    "path" to feature + (path?.let { ".$it" } ?: ""),
                    "server" to ConfigStore.identity.server,
                    "value" to (value?.toString()?.let(::shorten)
                        ?: SurfTranslations.translator.raw("config.get.not-set", language)),
                )
            )
            for (entry in entries.take(MAX_LISTED)) {
                appendNewline()
                append(
                    SurfTranslations.translate(
                        language, "config.get.entry",
                        "scope" to entry.scope,
                        "key" to entry.key,
                        "value" to shorten(entry.value),
                        "author" to entry.updatedBy,
                    )
                )
            }
            if (entries.size > MAX_LISTED) {
                appendNewline()
                append(SurfTranslations.translate(language, "config.get.more", "count" to entries.size - MAX_LISTED))
            }
        })
    }

    suspend fun set(language: String, feature: String, arguments: String, author: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(language, "config.argument.scope-help")
        if (args.words.size < 2) return failure(language, "config.set.usage")
        val path = args.words.first()
        if (!isValidPath(path)) return invalidPath(language, path)
        val value = parseValue(args.valueAfter(path))
        if (FileConfigs.manages(feature, path)) return inFile(language, feature, path)

        // A typo in the feature name would write entries nobody reads: the feature must run here
        // or have entries in the store (seeded by a server that runs it).
        if (!isKnownFeature(feature)) return failure(language, "config.set.unknown-feature", "feature" to feature)
        validateLocally(language, feature, path, value)?.let { return failure(it) }
        ConfigStore.rpcService.set(feature, args.scope.key, path, value.toString(), author)
        return reply(
            SurfTranslations.translate(
                language, if (feature == FEATURE_SWITCHES) "config.set.done-switch" else "config.set.done",
                "path" to "$feature.$path",
                "scope" to args.scope.key,
                "value" to shorten(value.toString()),
            )
        )
    }

    suspend fun reset(language: String, feature: String, arguments: String, author: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(language, "config.argument.scope-help")
        val path = args.words.firstOrNull() ?: return failure(language, "config.reset.usage")
        if (!isValidPath(path)) return invalidPath(language, path)
        if (FileConfigs.manages(feature, path)) return inFile(language, feature, path)
        val default = if (args.scope == ConfigScope.Global) defaultOf(feature, path) else null
        val removed = ConfigStore.rpcService.reset(feature, args.scope.key, path, default?.toString(), author)
        return reply(
            SurfTranslations.translate(
                language, "config.reset.done",
                "path" to "$feature.$path",
                "scope" to args.scope.key,
                "count" to removed,
            )
        )
    }

    /** Writes the effective config of [feature] for the scope to `config-export/<feature>.yml`. */
    suspend fun export(language: String, feature: String, arguments: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(language, "config.argument.scope-help")
        if (FileConfigs.manages(feature, null)) return inFile(language, feature, null)
        val tree = treeAt(feature, args.scope, ConfigStore.rpcService.entriesOf(feature))
        val file = exportFile(feature)
        file.parent.createDirectories()
        file.writeText(ConfigYaml.toYaml(tree))
        return reply(
            SurfTranslations.translate(
                language, "config.export.done",
                "file" to file.toString(),
                "scope" to args.scope.key,
                "command" to "/surfcore config import $feature ${scopeFlag(args.scope)}".trim(),
            )
        )
    }

    /**
     * Reads `config-export/<feature>.yml` and sets every top-level key whose value differs from
     * the current effective value of the scope.
     */
    suspend fun import(language: String, feature: String, arguments: String, author: String): CommandOutcome {
        val args = parseOrFail(arguments) ?: return failure(language, "config.argument.scope-help")
        if (FileConfigs.manages(feature, null)) return inFile(language, feature, null)
        val file = exportFile(feature)
        if (!file.exists()) return failure(language, "config.import.missing-file", "file" to file.toString())
        val imported = try {
            ConfigYaml.fromYaml(file.readText())
        } catch (e: Exception) {
            return failure(language, "config.import.invalid-yaml", "file" to file.toString(), "error" to e.message.orEmpty())
        }
        val current = treeAt(feature, args.scope, ConfigStore.rpcService.entriesOf(feature))
        val changed = imported.filter { (key, value) -> current[key] != value }
        if (changed.isEmpty()) return reply(SurfTranslations.translate(language, "config.import.unchanged"))
        changed.keys.firstOrNull { FileConfigs.manages(feature, it) }?.let { return inFile(language, feature, it) }
        for ((key, value) in changed) validateLocally(language, feature, key, value)?.let { return failure(it) }

        ConfigStore.rpcService.setAll(feature, args.scope.key, changed.mapValues { (_, v) -> v.toString() }, author)
        return reply(
            SurfTranslations.translate(
                language, "config.import.done",
                "scope" to args.scope.key,
                "keys" to changed.keys.joinToString(", "),
            )
        )
    }

    private fun failure(language: String, key: String, vararg placeholders: Pair<String, Any?>): CommandOutcome =
        failure(SurfTranslations.translate(language, key, *placeholders))

    /** The refusal for a config that is a file on each server, see [FileConfigs]. */
    private fun inFile(language: String, feature: String, path: String?) = failure(
        language, "config.file.managed",
        "path" to feature + (path?.let { ".$it" } ?: ""),
        "feature" to feature,
    )

    /** [tree] without the part of [feature] that is in a file. */
    private fun withoutFileConfigs(feature: String, tree: JsonObject) =
        JsonObject(tree.filterKeys { !FileConfigs.manages(feature, it) })

    private fun isValidPath(path: String) = runCatching { ConfigTree.segments(path) }.isSuccess

    private suspend fun isKnownFeature(feature: String): Boolean =
        feature in features() || ConfigStore.rpcService.entriesOf(feature).isNotEmpty()

    private fun invalidPath(language: String, path: String) = failure(language, "config.argument.invalid-path", "path" to path)

    /** The effective config of [feature] on this server (defaults included when registered here). */
    private fun effectiveTree(feature: String): JsonObject {
        val configs = ConfigStore.configsOf(feature)
        return if (configs.isEmpty()) {
            val entries = ConfigStore.entries
            withoutFileConfigs(
                feature,
                ConfigTree.resolve(feature, defaultsFor(feature, entries), entries, ConfigStore.identity.scopes)
            )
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
        return withoutFileConfigs(feature, ConfigTree.resolve(feature, defaultsFor(feature, entries), entries, scopes))
    }

    /**
     * The defaults layer for the admin commands: the jar defaults when [feature] is registered on
     * this server, otherwise the defaults seeded into the store by the servers that run it.
     * [ConfigTree.resolve] skips seeded entries, so without this a feature that is not registered
     * here (e.g. `chat` on the proxy) would resolve to only its edited keys: `export` would write
     * an incomplete file and `import` would take every unedited default as changed and pin it.
     */
    private fun defaultsFor(feature: String, entries: Collection<ConfigEntry>): JsonObject =
        if (ConfigStore.configsOf(feature).isEmpty()) ConfigTree.seededDefaults(feature, entries) else defaultsOf(feature)

    private fun defaultsOf(feature: String): JsonObject =
        ConfigStore.configsOf(feature).fold(JsonObject(emptyMap())) { tree, config -> ConfigTree.merge(tree, config.treeDefaults) as JsonObject }

    private fun defaultOf(feature: String, path: String): JsonElement? {
        val defaults = defaultsOf(feature)
        // Only top-level keys are seeded; a deeper path falls back to the seeded parent.
        return if ('.' in path) null else defaults[path]
    }

    /**
     * Checks [value] at [path] against the config class when [feature] is registered here, so a
     * typo does not reach every server. `null` when it fits (or cannot be checked here), otherwise
     * the error message in [language].
     */
    private fun validateLocally(language: String, feature: String, path: String, value: JsonElement): Component? {
        if (feature == FEATURE_SWITCHES) {
            return if (value is JsonPrimitive && !value.isString && value.content in setOf("true", "false")) null
            else SurfTranslations.translate(language, "config.validate.switch-boolean")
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
                ConfigTree.merge(config.json, value as? JsonObject
                    ?: return SurfTranslations.translate(language, "config.validate.not-object", "path" to path)) as JsonObject
            } else {
                ConfigTree.with(config.json, inner, ConfigTree.merge(ConfigTree.get(config.json, inner), value))
            }
            try {
                config.codec.decode(candidate)
            } catch (e: Exception) {
                return SurfTranslations.translate(
                    language, "config.validate.mismatch",
                    "path" to "$feature.$path",
                    "error" to e.message.orEmpty(),
                )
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
}
