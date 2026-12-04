package dev.slne.surf.monitoring.loki

import dev.slne.surf.monitoring.MonitoringIdentity
import java.io.ByteArrayOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.util.zip.GZIPOutputStream

/**
 * Builds the JSON body of Loki's push API (`POST /loki/api/v1/push`).
 *
 * Stream labels (low cardinality): `network`, `platform`, `server`, `category`, `level`.
 * Structured metadata (searchable, not indexed): `logger`, `thread`, `plugin`, `error_code`,
 * `player`, and every ThreadContext/event field (names sanitized to `[a-zA-Z0-9_]`, so
 * `fingerprint.result` becomes `fingerprint_result`).
 */
object LokiPushBody {
    /** Longest line pushed; Loki's default limit is 256 KB, and longer lines are rarely useful. */
    const val MAX_LINE_CHARS = 32 * 1024

    /** Context fields per line and the longest value; more is cut. */
    const val MAX_CONTEXT_FIELDS = 32
    const val MAX_CONTEXT_VALUE = 1024

    /** Metadata names the context cannot overwrite. */
    private val RESERVED = setOf("logger", "thread", "plugin", "error_code", "player")

    private val ANSI = Regex("\u001B\\[[;\\d]*[A-Za-z]")
    private val LEGACY_COLOR = Regex("§[0-9a-fk-orA-FK-OR]")
    private val INVALID_NAME_CHARS = Regex("[^a-zA-Z0-9_]")

    /**
     * The push body of [lines] for [identity]; [errorInfo] tells the code and plugin of a line's
     * throwable, [pluginOf] the plugin of a logger name. [redact] is applied to each line's whole
     * text, its stack trace included (see [render]).
     */
    fun build(
        identity: MonitoringIdentity,
        lines: List<LogLine>,
        errorInfo: (Throwable) -> LogErrorInfo? = { null },
        pluginOf: (String) -> String? = { null },
        redact: (String) -> String = { it },
    ): String {
        val byLevel = lines.groupBy { it.level }
        val out = StringBuilder(lines.size * 200 + 64)
        out.append("{\"streams\":[")
        var firstStream = true
        for ((level, streamLines) in byLevel) {
            if (!firstStream) out.append(',')
            firstStream = false
            out.append("{\"stream\":{")
            field(out, "network", identity.network, first = true)
            field(out, "platform", identity.platform)
            field(out, "server", identity.server)
            field(out, "category", identity.category)
            field(out, "level", level)
            out.append("},\"values\":[")
            streamLines.forEachIndexed { index, line ->
                if (index > 0) out.append(',')
                val info = line.thrown?.let { runCatching { errorInfo(it) }.getOrNull() }
                val plugin = line.plugin ?: info?.plugin ?: runCatching { pluginOf(line.logger) }.getOrNull()
                value(out, line, info?.code, plugin, redact)
            }
            out.append("]}")
        }
        out.append("]}")
        return out.toString()
    }

    private fun value(out: StringBuilder, line: LogLine, code: String?, plugin: String?, redact: (String) -> String) {
        out.append("[\"").append(line.epochNanos).append("\",")
        string(out, render(line, redact))
        out.append(",{")
        field(out, "logger", line.logger, first = true)
        field(out, "thread", line.thread)
        plugin?.let { field(out, "plugin", it) }
        code?.let { field(out, "error_code", it) }
        line.player?.let { field(out, "player", it) }
        var fields = 0
        for ((key, value) in line.context) {
            if (fields >= MAX_CONTEXT_FIELDS) break
            val name = metadataName(key) ?: continue
            if (name in RESERVED) continue
            field(out, name, value.take(MAX_CONTEXT_VALUE))
            fields++
        }
        out.append("}]")
    }

    /** [key] as a structured metadata name: `[a-zA-Z0-9_]`, not starting with a digit. */
    fun metadataName(key: String): String? {
        val name = key.trim().replace(INVALID_NAME_CHARS, "_")
        if (name.isEmpty() || name.all { it == '_' }) return null
        return if (name.first().isDigit()) "_$name" else name
    }

    /**
     * The text of [line]: the message without colour codes, plus the stack trace if any, through
     * [redact] as a whole. The stack trace holds the exception messages (Bukkit's
     * `CommandException` carries the command line, a `ConnectException` the address), so redacting
     * only the message would ship them.
     */
    fun render(line: LogLine, redact: (String) -> String = { it }): String {
        var text = clean(line.message)
        line.thrown?.let { thrown ->
            val trace = StringWriter()
            runCatching { thrown.printStackTrace(PrintWriter(trace)) }
            text = if (text.isEmpty()) trace.toString().trimEnd() else "$text\n${trace.toString().trimEnd()}"
        }
        text = redact(text)
        return if (text.length > MAX_LINE_CHARS) text.take(MAX_LINE_CHARS) + "… (truncated)" else text
    }

    fun clean(message: String): String = message.replace(ANSI, "").replace(LEGACY_COLOR, "")

    private fun field(out: StringBuilder, key: String, value: String, first: Boolean = false) {
        if (!first) out.append(',')
        string(out, key)
        out.append(':')
        string(out, value)
    }

    /** Appends [value] as a JSON string. */
    fun string(out: StringBuilder, value: String) {
        out.append('"')
        for (char in value) {
            when (char) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (char < ' ') {
                    out.append("\\u").append(String.format("%04x", char.code))
                } else {
                    out.append(char)
                }
            }
        }
        out.append('"')
    }

    fun gzip(body: String): ByteArray {
        val bytes = ByteArrayOutputStream(body.length / 4 + 64)
        GZIPOutputStream(bytes).use { it.write(body.toByteArray(Charsets.UTF_8)) }
        return bytes.toByteArray()
    }
}
