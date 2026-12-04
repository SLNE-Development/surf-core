package dev.slne.surf.core.api.feature

import dev.slne.surf.api.core.util.requiredService
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.ServiceConfigurationError
import java.util.concurrent.ConcurrentHashMap
import dev.slne.surf.core.api.InternalSurfCoreApi

/**
 * Thrown by every call of a feature's API on a server where that feature is switched off (or
 * refused to start because a feature it needs is off), so a plugin relying on it notices at once
 * instead of silently getting wrong values. Also thrown on a platform that does not provide the
 * feature's API at all (see the README's feature table), instead of a `ServiceConfigurationError`.
 */
public class FeatureDisabledException @JvmOverloads constructor(
    public val feature: String,
    public val server: String,
    message: String = "$feature is disabled on $server",
) : IllegalStateException(message)

/**
 * Which surf-core features run on this server. Features can be switched off per server or
 * category in the config store; a switched-off feature loads nothing and its API throws
 * [FeatureDisabledException].
 */
public object SurfFeatures {
    @Volatile
    private var server: String = "unknown"

    @Volatile
    private var enabled: Set<String>? = null

    @Volatile
    private var disabled: Set<String> = emptySet()

    /** Features whose API this platform does not provide at all, see [guard]. */
    private val unavailable: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * Whether [feature] runs on this server. Before the server decided its features, and for
     * features this platform does not host but whose API it still answers (e.g. reading the
     * network-wide vanish state on Velocity), this is `true`. `false` for a feature whose API this
     * platform does not provide, once that API was first used.
     */
    public fun isEnabled(feature: String): Boolean = feature !in disabled && feature !in unavailable

    /** The features running on this server (empty until decided). */
    public fun enabledFeatures(): Set<String> = enabled.orEmpty()

    /** The features this platform hosts but that are off on this server. */
    public fun disabledFeatures(): Set<String> = disabled

    /** Throws [FeatureDisabledException] when [feature] is off on this server. */
    public fun requireEnabled(feature: String) {
        if (feature in disabled) throw FeatureDisabledException(feature, server)
        if (feature in unavailable) {
            throw FeatureDisabledException(feature, server, "$feature is not available on this platform ($server)")
        }
    }

    /** Called once by the surf-core platform plugin when it decided its features. */
    @InternalSurfCoreApi
    public fun install(server: String, enabled: Set<String>, disabled: Set<String>) {
        this.server = server
        this.enabled = enabled
        this.disabled = disabled
    }

    /**
     * [target] behind a proxy that calls [requireEnabled] for [feature] before every method of
     * [type] (not for `equals`, `hashCode`, `toString`). A `null` [target] (this platform has no
     * implementation) makes [feature] unavailable: every call throws [FeatureDisabledException].
     */
    @InternalSurfCoreApi
    public fun <T : Any> guard(feature: String, type: Class<T>, target: T?): T {
        if (target == null) unavailable += feature
        val proxy = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            if (method.declaringClass == Any::class.java && target == null) {
                return@newProxyInstance when (method.name) {
                    "equals" -> proxy === args?.firstOrNull()
                    "hashCode" -> System.identityHashCode(proxy)
                    else -> "${type.simpleName}($feature unavailable)"
                }
            }
            if (method.declaringClass != Any::class.java) requireEnabled(feature)
            try {
                method.invoke(target, *(args ?: emptyArray()))
            } catch (e: InvocationTargetException) {
                throw e.targetException
            }
        }
        return type.cast(proxy)
    }
}

/**
 * The implementation of the API [T] of [feature], guarded by [SurfFeatures.guard]: the API
 * entry points (`SurfTabApi`, `SurfChatApi`, …) use this instead of `requiredService`. On a
 * platform without an implementation every call throws [FeatureDisabledException] (a plugin can
 * catch it), not the `ServiceConfigurationError` of `requiredService`.
 */
@InternalSurfCoreApi
public inline fun <reified T : Any> requiredFeatureService(feature: String): T {
    val target = try {
        requiredService<T>()
    } catch (_: ServiceConfigurationError) {
        null
    }
    return SurfFeatures.guard(feature, T::class.java, target)
}
