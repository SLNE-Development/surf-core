package dev.slne.surf.monitoring.privacy

import java.util.*

/**
 * Removes personal data from what leaves the server for Loki and the error reporter: IP addresses
 * and the arguments of private commands (private messages, passwords of login plugins). Best
 * effort: it knows the common shapes (Paper's login line, "issued server command"), not every
 * plugin's own log format. See docs/monitoring.md, "Personal data".
 */
object LogPrivacy {
    /** Written instead of an IP address. */
    const val ADDRESS = "<ip>"

    /** Written instead of the arguments of a private command. */
    const val ARGUMENTS = "<redacted>"

    /** Commands whose arguments are never shipped: private messages and login plugins. */
    val DEFAULT_PRIVATE_COMMANDS: Set<String> = setOf(
        "msg", "tell", "w", "whisper", "m", "t", "pm", "dm", "r", "reply", "mail", "teammsg", "tm",
        "login", "l", "log", "register", "reg", "changepassword", "changepw",
    )

    /**
     * The private commands in use (the config's `privateCommands`, set by
     * `MonitoringRuntime.configure`); the default of the functions below.
     */
    @Volatile
    var privateCommands: Set<String> = DEFAULT_PRIVATE_COMMANDS

    private val ipv4 = Regex("""(?<![\d.])(?:\d{1,3}\.){3}\d{1,3}(?![\d.])""")

    // full form (8 groups) or a compressed form with `::` and a group before it; not inside a
    // word (`Foo::bar`, `x::int`), times like 12:34:56 do not match
    private val ipv6 = Regex(
        """(?<![0-9A-Za-z_:])(?:(?:[0-9A-Fa-f]{1,4}:){7}[0-9A-Fa-f]{1,4}|(?:[0-9A-Fa-f]{1,4}:){1,6}:(?:[0-9A-Fa-f]{1,4}(?::[0-9A-Fa-f]{1,4}){0,5})?)(?![0-9A-Za-z_:])"""
    )

    /**
     * Texts after which a log line carries a command line (Paper's command log, command failures),
     * with the text that ends the command line, if not the end of the line. Bukkit's
     * `CommandException` message is `Unhandled exception executing '<command line>' in <command>`;
     * it reaches the shipped text through the stack trace.
     */
    private val COMMAND_MARKERS = listOf(
        "issued server command: " to null,
        "Command exception: " to null,
        "Unhandled exception executing '" to "' in ",
    )

    /** [text] with every IPv4 and IPv6 address replaced by [ADDRESS]. */
    fun redactAddresses(text: String): String {
        if (text.none { it == '.' || it == ':' }) return text
        // an address has a digit somewhere; `dead::beef` style words are left alone
        return ipv6.replace(ipv4.replace(text, ADDRESS)) { if (it.value.any(Char::isDigit)) ADDRESS else it.value }
    }

    /**
     * A command line (`/msg Notch hi`, with or without `/`) without the arguments of the
     * [privateCommands] (labels matched without namespace and case) and without IP addresses.
     */
    fun commandLine(line: String, privateCommands: Set<String> = this.privateCommands): String {
        val trimmed = line.trimStart()
        val label = trimmed.substringBefore(' ')
        val bare = label.removePrefix("/").substringAfter(':').lowercase(Locale.ROOT)
        if (bare in privateCommands && trimmed.length > label.length) return "$label $ARGUMENTS"
        return redactAddresses(line)
    }

    /**
     * A log line as shipped: on each of its lines (a rendered stack trace included) the command of
     * an "issued server command" or command failure through [commandLine], every IP address replaced.
     */
    fun logLine(message: String, privateCommands: Set<String> = this.privateCommands): String {
        if ('\n' !in message) return singleLine(message, privateCommands)
        return message.split('\n').joinToString("\n") { singleLine(it, privateCommands) }
    }

    private fun singleLine(line: String, privateCommands: Set<String>): String {
        var found: Pair<Int, Pair<String, String?>>? = null
        for (marker in COMMAND_MARKERS) {
            val at = line.indexOf(marker.first)
            if (at >= 0 && (found == null || at < found.first)) found = at to marker
        }
        val (at, marker) = found ?: return redactAddresses(line)
        val start = at + marker.first.length
        val end = marker.second?.let { line.lastIndexOf(it).takeIf { index -> index >= start } } ?: line.length
        return redactAddresses(line.substring(0, start)) +
                commandLine(line.substring(start, end), privateCommands) +
                redactAddresses(line.substring(end))
    }
}
