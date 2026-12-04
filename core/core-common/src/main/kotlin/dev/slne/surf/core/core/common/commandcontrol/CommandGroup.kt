package dev.slne.surf.core.core.common.commandcontrol

import dev.slne.surf.core.core.common.config.ConfigScope
import kotlinx.serialization.Serializable

/**
 * One commandcontrol group, a row of `"surf-core".command_control_groups`: the [commands]
 * (lowercase labels without `/`) that players holding [permission] may see and run on servers of
 * [scope] (`global`, `category:<c>` or `server:<s>`).
 *
 * An empty [permission] opens the commands to everybody. A group of a narrower scope replaces the
 * group of the same [name] of a wider scope; with no [commands] it switches the group off there.
 */
@Serializable
data class CommandGroup(
    val scope: String,
    val name: String,
    val permission: String,
    val commands: List<String>,
    val updatedAt: Long = 0,
    val updatedBy: String = DEFAULT_AUTHOR,
) {
    /** Whether everybody may use the commands (no permission needed). */
    val everybody get() = permission.isEmpty()

    companion object {
        /** [updatedBy] of the groups seeded from [CommandControlDefaults]. */
        const val DEFAULT_AUTHOR = "default"

        /** Group names: lowercase letters, digits, `-`, `_`, at most 64 characters. */
        val NAME_PATTERN = Regex("^[a-z0-9_-]{1,64}$")

        /** Command labels as typed after the `/` (`friend`, `/wand` for `//wand`, `plugin:cmd`). */
        val COMMAND_PATTERN = Regex("^[^\\s]{1,64}$")
    }
}

/** The groups that apply to one server, see [CommandGroups.resolve]. */
object CommandGroups {
    /**
     * The effective groups of a server whose scopes are [scopes] (least specific first): per name
     * the group of the most specific scope; groups without commands are left out. Sorted by name.
     */
    fun resolve(groups: Collection<CommandGroup>, scopes: List<ConfigScope>): List<CommandGroup> {
        val precedence = scopes.withIndex().associate { (index, scope) -> scope.key to index }
        return groups
            .filter { it.scope in precedence }
            .groupBy { it.name }
            .mapNotNull { (_, candidates) -> candidates.maxBy { precedence.getValue(it.scope) } }
            .filter { it.commands.isNotEmpty() }
            .sortedBy { it.name }
    }

    /** The labels a sender with [hasPermission] may use according to [groups]. */
    fun allowedCommands(groups: Collection<CommandGroup>, hasPermission: (String) -> Boolean): Set<String> =
        groups.asSequence()
            .filter { it.everybody || hasPermission(it.permission) }
            .flatMap { it.commands }
            .toSet()

    /**
     * [command] as stored: lowercase, without the leading `/` (so `//wand` becomes `/wand`). Only
     * for what a player or admin typed: a label the server already knows (command map, command
     * tree) carries no command slash, use [label] for those.
     */
    fun normalize(command: String): String = command.trim().removePrefix("/").lowercase()

    /**
     * A label as the server registers it (command map key, `PlayerCommandSendEvent` entry) in the
     * stored form: only lowercased, its own `/` stays (WorldEdit's `//wand` is registered as `/wand`).
     */
    fun label(registered: String): String = registered.lowercase()

    /**
     * The labels opened by `allowSlashCommands`: every registered label starting with `/`
     * (WorldEdit's `/wand`, typed `//wand`), as [label]s.
     */
    fun slashCommands(registered: Collection<String>): Set<String> =
        registered.asSequence().filter { it.startsWith("/") }.map(::label).toSet()

    /**
     * Whether a command suggestion request ([request], the raw text of the packet, with or without
     * the leading `/`) may be answered for a player who may use [allowed]. The server answers both
     * forms, so the label is taken the same way for both. Requests for the root (no space: the
     * label is still being typed) are refused: the vanilla client completes labels from its
     * (filtered) command tree, and the server would answer with every label of the full tree.
     */
    fun suggestionAllowed(request: String, allowed: Set<String>): Boolean {
        if (!request.trimStart().contains(' ')) return false
        return request.commandLabel in allowed
    }
}

/**
 * The label of a typed command line (`/Friend add x` → `friend`, `//wand` → `/wand`): the first
 * word, lowercase, without the leading `/`.
 */
val String.commandLabel: String
    get() = CommandGroups.normalize(trimStart().substringBefore(' '))
