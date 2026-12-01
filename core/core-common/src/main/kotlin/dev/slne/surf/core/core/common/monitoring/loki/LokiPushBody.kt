package dev.slne.surf.core.core.common.monitoring.loki

import dev.slne.surf.core.core.common.monitoring.MonitoringIdentity
import java.io.ByteArrayOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.util.zip.GZIPOutputStream

/**
 * Builds the JSON body of Loki's push API (`POST /loki/api/v1/push`).
 *
 * Stream labels (low cardinality): `network`, `platform`, `server`, `category`, `level`.
 * Structured metadata (searchable, not indexed): `logger`, `thread`, `plugin`, `error_code`,
 * `player`.
 */
object LokiPushBody {
    /** Longest line pushed; Loki's default limit is 256 KB, and longer lines are rarely useful. */
    const val MAX_LINE_CHARS = 32 * 1024

    private val ANSI = Regex("\u001B\\[[;\\d]*[A-Za-z]")
    private val LEGACY_COLOR = Regex("§[0-9a-fk-orA-FK-OR]")

    /**
     * The push body of [lines] for [identity]; [errorInfo] tells the code and plugin of a line's
     * throwable.
     */
    fun build(
        identity: MonitoringIdentity,
        lines: List<LogLine>,
        errorInfo: (Throwable) -> LogErrorInfo? = { null },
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
                value(out, line, line.thrown?.let { runCatching { errorInfo(it) }.getOrNull() })
            }
            out.append("]}")
        }
        out.append("]}")
        return out.toString()
    }

    private fun value(out: StringBuilder, line: LogLine, info: LogErrorInfo?) {
        out.append("[\"").append(line.epochNanos).append("\",")
        string(out, render(line))
        out.append(",{")
        field(out, "logger", line.logger, first = true)
        field(out, "thread", line.thread)
        info?.plugin?.let { field(out, "plugin", it) }
        info?.code?.let { field(out, "error_code", it) }
        line.player?.let { field(out, "player", it) }
        out.append("}]")
    }

    /** The text of [line]: the message without colour codes, plus the stack trace if any. */
    fun render(line: LogLine): String {
        var text = clean(line.message)
        line.thrown?.let { thrown ->
            val trace = StringWriter()
            runCatching { thrown.printStackTrace(PrintWriter(trace)) }
            text = if (text.isEmpty()) trace.toString().trimEnd() else "$text\n${trace.toString().trimEnd()}"
        }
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
