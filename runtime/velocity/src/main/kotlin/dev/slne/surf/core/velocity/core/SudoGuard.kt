package dev.slne.surf.core.velocity.core

/**
 * Commands that may not be run on a backend through `service <service> sudo`: they hand out
 * permissions. A guard against slips, not a security boundary: `sudo` is console access to the
 * backend (any plugin command, aliases included), granted with its own permission.
 */
private val blockedSudoCommands =
    setOf("lp", "lpb", "lpv", "luckperms", "luckpermsbungee", "luckpermsvelocity", "perm", "perms", "permission", "permissions", "op", "deop")

/**
 * The blocked command [commandLine] would run, if any: its label and, for `execute … run <cmd>`
 * chains, every label after a `run`, each without a leading `/` and a `namespace:` prefix,
 * compared exactly (case-insensitive), so `lpx` is allowed and `minecraft:op` or
 * `execute as @a run lp …` are not.
 */
internal fun blockedSudoCommand(commandLine: String): String? {
    val tokens = commandLine.trim().split(' ', '\t').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    val labels = buildList {
        add(tokens.first())
        tokens.forEachIndexed { index, token -> if (token.equals("run", ignoreCase = true)) tokens.getOrNull(index + 1)?.let(::add) }
    }
    return labels
        .map { it.removePrefix("/").substringAfter(':').lowercase() }
        .firstOrNull { it in blockedSudoCommands }
}
