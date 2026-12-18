package dev.slne.surf.monitoring.error

import io.sentry.Sentry
import java.util.IdentityHashMap

/**
 * Who caused an error: the [plugin] that threw it, the plugin whose code started the call chain
 * ([entrypointPlugin], e.g. the plugin whose listener or task ran), the host's [feature] (when the
 * host's `featureOf` knows one of the classes) and the [fingerprint] GlitchTip groups events by.
 */
data class Attribution(
    val plugin: String?,
    val entrypointPlugin: String?,
    val feature: String?,
    val fingerprint: List<String>,
)

/**
 * Frames in, attribution out. Pure: the owner of a class comes from the `ownerOf` lookup passed in,
 * so the platform decides what a plugin is and tests can use a map.
 *
 * Frames are read from the deepest cause first, because wrappers such as Paper's `EventException("Could not
 * pass event …")` only add server frames on top of the real failure; the causing plugin is the
 * first frame (in throw order) whose class a plugin's class loader defined.
 */
object ErrorAttribution {
    /** How many frames of the causing code take part in the fingerprint. */
    const val FINGERPRINT_FRAMES = 5

    private const val MAX_CHAIN = 8

    /** Where Sentry lives at runtime (relocated in shaded jars). */
    private val SENTRY_PACKAGE = Sentry::class.java.name.substringBeforeLast('.') + "."

    /**
     * Packages no plugin owns: the JDK, the server, shared libraries the server provides. Asking a
     * class loader about them would only cost time.
     */
    private val NEVER_BLAMED = listOf(
        "java.", "javax.", "jdk.", "sun.", "com.sun.",
        "kotlin.", "kotlinx.",
        "net.minecraft.", "com.mojang.", "org.bukkit.", "org.spigotmc.", "io.papermc.",
        "com.destroystokyo.", "ca.spottedleaf.", "co.aikar.",
        "com.velocitypowered.", "net.minestom.",
        "io.netty.", "net.kyori.", "com.google.", "org.slf4j.", "org.apache.logging.",
        "io.sentry.", SENTRY_PACKAGE,
    )

    private const val DOLLAR = '$'
    private val LAMBDA_CLASS = Regex(Regex.escape("$DOLLAR${DOLLAR}Lambda") + ".*")
    private val NUMBERED_SEGMENT = Regex(Regex.escape("$DOLLAR") + "\\d+")
    private val NUMBERED_METHOD_SUFFIX = Regex(Regex.escape("$DOLLAR") + "\\d+\$")
    private val LAMBDA_REPLACEMENT = Regex.escapeReplacement("$DOLLAR${DOLLAR}Lambda")
    private val SEGMENT_REPLACEMENT = Regex.escapeReplacement("$DOLLAR")

    /**
     * Resolves [throwable].
     *
     * @param ownerOf the plugin that defined the class with the given name, `null` if none did
     * @param isFramework whether a plugin only runs other plugins' code (surf-api, CommandAPI, the
     * RabbitMQ and Redis plugins, see [isFrameworkPlugin]); such a plugin is blamed only when no
     * other plugin is on the stack
     * @param featureOf the host's feature a class belongs to (surf-core: from its package), if any
     */
    fun resolve(
        throwable: Throwable,
        ownerOf: (String) -> String?,
        isFramework: (String) -> Boolean = { false },
        featureOf: (String) -> String? = { null },
    ): Attribution {
        val chain = chainOf(throwable)
        val owners = HashMap<String, String?>()
        fun owner(className: String): String? {
            if (NEVER_BLAMED.any { className.startsWith(it) }) return null
            return owners.getOrPut(className) { runCatching { ownerOf(className) }.getOrNull() }
        }

        var chosen: Throwable = chain.last()
        var throwerIndex = -1
        var plugin: String? = null
        var entrypoint: String? = null

        for (candidate in chain.asReversed()) {
            val frames = candidate.stackTrace
            var firstOwned = -1
            var firstNonFramework = -1
            var lastOwner: String? = null
            for ((index, frame) in frames.withIndex()) {
                val frameOwner = owner(frame.className) ?: continue
                if (firstOwned < 0) firstOwned = index
                if (firstNonFramework < 0 && !isFramework(frameOwner)) firstNonFramework = index
                lastOwner = frameOwner
            }
            if (firstOwned < 0) continue

            chosen = candidate
            throwerIndex = if (firstNonFramework >= 0) firstNonFramework else firstOwned
            plugin = owner(frames[throwerIndex].className)
            entrypoint = lastOwner
            break
        }

        val frames = chosen.stackTrace
        if (throwerIndex < 0) {
            throwerIndex = frames.indexOfFirst { frame -> NEVER_BLAMED.none { frame.className.startsWith(it) } }
                .coerceAtLeast(0)
        }

        val feature = sequenceOf(chosen).plus(chain.asReversed())
            .flatMap { it.stackTrace.asSequence() }
            .firstNotNullOfOrNull { frame -> runCatching { featureOf(frame.className) }.getOrNull() }

        // The causing code: from the causing frame on, only frames of plugins (the server's event
        // bus, scheduler and reflection between them say nothing about the cause). Without any
        // plugin on the stack, the frames from the first non-JDK/server one on.
        val pluginFrames = if (plugin != null) {
            frames.drop(throwerIndex).filter { owner(it.className) != null }
        } else {
            frames.drop(throwerIndex)
        }
        val fingerprint = buildList {
            add(chosen.javaClass.name)
            pluginFrames.take(FINGERPRINT_FRAMES).forEach { add(normalise(it)) }
        }

        return Attribution(plugin, entrypoint, feature, fingerprint)
    }

    /**
     * The plugins of the network that only carry other plugins' code: surf-api (command and
     * coroutine helpers), CommandAPI, the RabbitMQ and Redis plugins, packetevents.
     */
    fun isFrameworkPlugin(name: String): Boolean {
        val lower = name.lowercase()
        return FRAMEWORK_PREFIXES.any { lower.startsWith(it) }
    }

    /** surf-api's Paper plugin is called `surf-paper-api`, its Velocity plugin `surf-api-velocity`. */
    private val FRAMEWORK_PREFIXES =
        listOf("surf-api", "surf-paper-api", "surf-rabbitmq", "surf-redis", "commandapi", "packetevents")

    /**
     * One frame as it takes part in the fingerprint: class and method without line number, and
     * without the counters the compiler gives lambdas and anonymous classes, so a rebuild does not
     * split a group.
     */
    fun normalise(frame: StackTraceElement): String {
        val type = frame.className
            .replace(LAMBDA_CLASS, LAMBDA_REPLACEMENT)
            .replace(NUMBERED_SEGMENT, SEGMENT_REPLACEMENT)
        val method = frame.methodName.replace(NUMBERED_METHOD_SUFFIX, "")
        return "$type.$method"
    }

    /** [throwable] and its causes, outermost first, without cycles. */
    fun chainOf(throwable: Throwable): List<Throwable> {
        val seen = IdentityHashMap<Throwable, Boolean>()
        val out = ArrayList<Throwable>(4)
        var current: Throwable? = throwable
        while (current != null && out.size < MAX_CHAIN) {
            // An overridden getCause can point back into the chain.
            if (seen.put(current, true) != null) break
            out += current
            current = runCatching { current.cause }.getOrNull()
        }
        return out
    }
}
