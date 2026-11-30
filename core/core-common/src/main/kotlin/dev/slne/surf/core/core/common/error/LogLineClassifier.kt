package dev.slne.surf.core.core.common.error

/**
 * Tells from the text of an error log line where the failure happened. The servers log the
 * failures they catch for plugins with fixed texts; this turns them into the `capture` tag plus
 * `event`/`command`/`task` tags and the plugin the server named (`plugin.reported`, used when the
 * stack names no plugin).
 */
object LogLineClassifier {
    data class Classified(val capture: Capture, val tags: Map<String, String>)

    private class Pattern(val capture: Capture, val regex: Regex, val tags: (MatchResult) -> Map<String, String>)

    private val PATTERNS = listOf(
        // Paper/Bukkit: "Could not pass event PlayerJoinEvent to surf-core-paper v3.0.0"
        Pattern(Capture.LISTENER, Regex("""Could not pass event (\S+) to (\S+)""")) {
            mapOf("event" to it.groupValues[1], "plugin.reported" to it.groupValues[2])
        },
        // Velocity: "Couldn't pass PostLoginEvent to surf-core-velocity 3.0.0"
        Pattern(Capture.LISTENER, Regex("""Couldn't pass (\S+) to (\S+)""")) {
            mapOf("event" to it.groupValues[1], "plugin.reported" to it.groupValues[2])
        },
        // Bukkit: "Plugin dummy v1.0 generated an exception while executing task 42"
        Pattern(Capture.TASK, Regex("""Plugin (\S+) .*generated an exception while executing task (\S+)""")) {
            mapOf("plugin.reported" to it.groupValues[1], "task" to it.groupValues[2])
        },
        // Paper (WARN): "[dummy] Task #28 for dummy v1.0.0 generated an exception"
        Pattern(Capture.TASK, Regex("""Task #(\S+) for (\S+) .*generated an exception""")) {
            mapOf("task" to it.groupValues[1], "plugin.reported" to it.groupValues[2])
        },
        // Velocity: "Exception in task … by plugin dummy"
        Pattern(Capture.TASK, Regex("""Exception in task .* by plugin (\S+)""")) {
            mapOf("plugin.reported" to it.groupValues[1])
        },
        // Paper (Brigadier): "Command exception: /surfcore core …"
        Pattern(Capture.COMMAND, Regex("""Command exception: (/?.*)""")) {
            mapOf("command" to it.groupValues[1].take(200))
        },
        // CommandAPI: "Unhandled exception executing 'surfcore core …'"
        Pattern(Capture.COMMAND, Regex("""Unhandled exception executing '(.*)'""")) {
            mapOf("command" to it.groupValues[1].take(200))
        },
        // Velocity: "Unable to invoke command /hub for …"
        Pattern(Capture.COMMAND, Regex("""Unable to invoke command (\S+)""")) {
            mapOf("command" to it.groupValues[1].take(200))
        },
        // Bukkit: "Unhandled exception executing command 'x' in plugin y"
        Pattern(Capture.COMMAND, Regex("""Unhandled exception executing command '(.*)' in plugin (\S+)""")) {
            mapOf("command" to it.groupValues[1].take(200), "plugin.reported" to it.groupValues[2])
        },
    )

    fun classify(message: String?): Classified {
        if (message != null) {
            for (pattern in PATTERNS) {
                val match = pattern.regex.find(message) ?: continue
                return Classified(pattern.capture, pattern.tags(match))
            }
        }
        return Classified(Capture.LOG, emptyMap())
    }
}
