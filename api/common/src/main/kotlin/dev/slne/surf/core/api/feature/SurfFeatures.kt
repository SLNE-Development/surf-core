package dev.slne.surf.core.api.feature

import dev.slne.surf.api.core.util.requiredService
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import org.jetbrains.annotations.ApiStatus

/**
 * Thrown by every call of a feature's API on a server where that feature is switched off (or
 * refused to start because a feature it needs is off), so a plugin relying on it notices at once
 * instead of silently getting wrong values.
 */
class FeatureDisabledException(val feature: String, val server: String) :
    IllegalStateException("$feature is disabled on $server")

/**
 * Which surf-core features run on this server. Features can be switched off per server or
 * category in the config store; a switched-off feature loads nothing and its API throws
 * [FeatureDisabledException].
 */
object SurfFeatures {
    @Volatile
    private var server: String = "unknown"

    @Volatile
    private var enabled: Set<String>? = null

    @Volatile
    private var disabled: Set<String> = emptySet()

    /**
     * Whether [feature] runs on this server. Before the server decided its features, and for
     * features this platform does not host at all, this is `true`.
     */
    fun isEnabled(feature: String): Boolean = feature !in disabled

    /** The features running on this server (empty until decided). */
    fun enabledFeatures(): Set<String> = enabled.orEmpty()

    /** The features this platform hosts but that are off on this server. */
    fun disabledFeatures(): Set<String> = disabled

    /** Throws [FeatureDisabledException] when [feature] is off on this server. */
    fun requireEnabled(feature: String) {
        if (feature in disabled) throw FeatureDisabledException(feature, server)
    }

    /** Called once by the surf-core platform plugin when it decided its features. */
    @ApiStatus.Internal
    fun install(server: String, enabled: Set<String>, disabled: Set<String>) {
        this.server = server
        this.enabled = enabled
        this.disabled = disabled
    }

    /**
     * [target] behind a proxy that calls [requireEnabled] for [feature] before every method of
     * [type] (not for `equals`, `hashCode`, `toString`).
     */
    @ApiStatus.Internal
    fun <T : Any> guard(feature: String, type: Class<T>, target: T): T {
        val proxy = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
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
 * entry points (`SurfTabApi`, `SurfChatApi`, …) use this instead of `requiredService`.
 */
@ApiStatus.Internal
inline fun <reified T : Any> requiredFeatureService(feature: String): T =
    SurfFeatures.guard(feature, T::class.java, requiredService<T>())
