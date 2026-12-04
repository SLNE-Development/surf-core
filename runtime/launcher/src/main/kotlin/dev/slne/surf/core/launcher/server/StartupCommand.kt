package dev.slne.surf.core.launcher.server

import dev.slne.surf.core.launcher.api.LauncherConstants

/**
 * Builds the server's command line and environment.
 *
 * - [arguments] (the YAML list `server-startup-arguments`) wins; otherwise [command] is split like
 *   a POSIX shell splits words: whitespace separates, single and double quotes group and may sit
 *   inside a word (`-Dkey="a b"` is one argument `-Dkey=a b`), a backslash escapes the next
 *   character outside single quotes.
 * - `${NAME}` is replaced with the environment variable `NAME` (e.g. `-Xmx${SERVER_MEMORY}M`).
 * - The launch marker goes into the environment ([LauncherConstants.ENV_LAUNCHED_BY_CORE]). For a
 *   `java` command it is also passed as `-D` option right after the executable, for plugins that
 *   only know the system property.
 */
object StartupCommand {
    private val placeholderPattern = Regex("""\$\{([A-Za-z_][A-Za-z0-9_]*)}""")

    data class Result(val command: List<String>, val unresolvedPlaceholders: Set<String>)

    fun build(
        command: String,
        arguments: List<String>,
        environment: Map<String, String>,
        marker: Boolean = true
    ): Result {
        val unresolved = linkedSetOf<String>()
        val parts = (arguments.takeIf { it.isNotEmpty() } ?: tokenize(command))
            .map { part ->
                placeholderPattern.replace(part) { match ->
                    val name = match.groupValues[1]
                    environment[name] ?: run {
                        unresolved += name
                        match.value
                    }
                }
            }
            .toMutableList()

        require(parts.isNotEmpty() && parts.first().isNotBlank()) {
            "The server startup command is empty (server-startup-command / server-startup-arguments)"
        }

        val flag = "-D${LauncherConstants.PROPERTY_LAUNCHED_BY_CORE}"
        if (marker && isJavaExecutable(parts.first()) && parts.none { it == flag || it.startsWith("$flag=") }) {
            parts.add(1, flag)
        }

        return Result(parts, unresolved)
    }

    /**
     * Applies the launch marker (only if the launcher can announce the server, [marker]) and strips
     * the launcher's own secrets from the server's environment.
     */
    fun prepareEnvironment(environment: MutableMap<String, String>, marker: Boolean = true) {
        if (marker) {
            environment[LauncherConstants.ENV_LAUNCHED_BY_CORE] = "true"
        } else {
            environment.remove(LauncherConstants.ENV_LAUNCHED_BY_CORE)
        }
        LAUNCHER_ONLY_VARIABLES.forEach(environment::remove)
    }

    /** Variables only the launcher needs; the server and its plugins must not see them. */
    val LAUNCHER_ONLY_VARIABLES = setOf("SURF_GITHUB_TOKEN", "SURF_GITHUB_TOKEN_FILE")

    fun isJavaExecutable(executable: String): Boolean {
        val name = executable.substringAfterLast('/').substringAfterLast('\\').lowercase()
        return name == "java" || name == "java.exe"
    }

    fun tokenize(command: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inToken = false
        var quote: Char? = null
        var index = 0

        while (index < command.length) {
            val char = command[index]
            when {
                quote == '\'' -> if (char == '\'') quote = null else current.append(char)
                quote == '"' -> when {
                    char == '"' -> quote = null
                    char == '\\' && index + 1 < command.length && command[index + 1] in "\"\\$" -> {
                        current.append(command[index + 1])
                        index++
                    }

                    else -> current.append(char)
                }

                char == '\'' || char == '"' -> {
                    quote = char
                    inToken = true
                }

                char == '\\' && index + 1 < command.length -> {
                    current.append(command[index + 1])
                    inToken = true
                    index++
                }

                char.isWhitespace() -> if (inToken) {
                    tokens += current.toString()
                    current.clear()
                    inToken = false
                }

                else -> {
                    current.append(char)
                    inToken = true
                }
            }
            index++
        }

        require(quote == null) { "Unclosed $quote quote in the server startup command" }
        if (inToken) {
            tokens += current.toString()
        }
        return tokens
    }
}
