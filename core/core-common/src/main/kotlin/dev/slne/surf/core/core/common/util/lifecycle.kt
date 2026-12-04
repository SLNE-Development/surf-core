package dev.slne.surf.core.core.common.util

import dev.slne.surf.api.core.util.logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private val log = logger()

/**
 * Runs the shutdown steps [steps] declares, in order. Every step runs, whatever the previous one
 * did: a step runs in [NonCancellable] (a cancelled caller must not skip the cleanup that
 * follows) and anything it throws, including a [CancellationException] from its own
 * `withTimeout`, is logged and swallowed.
 *
 * Used by every plugin main and the microservice, so a failing feature `onDisable` or a failing
 * disconnect never leaves the remaining connections open:
 * ```
 * runShutdownSteps {
 *     for (feature in features.asReversed()) step("feature ${feature.id}") { feature.onDisable() }
 *     step("connections") { SurfCoreClient.disable() }
 * }
 * ```
 *
 * Returns the names of the steps that failed.
 */
suspend fun runShutdownSteps(steps: ShutdownSteps.() -> Unit): List<String> {
    val failed = mutableListOf<String>()
    for ((name, step) in ShutdownSteps().apply(steps).steps) {
        try {
            withContext(NonCancellable) { step() }
        } catch (e: Exception) {
            failed += name
            log.atSevere().withCause(e).log("Shutdown step '%s' failed", name)
        } catch (e: LinkageError) {
            // A class that can no longer be loaded while the plugin's class loader closes.
            failed += name
            log.atSevere().withCause(e).log("Shutdown step '%s' failed", name)
        }
    }
    return failed
}

/** The steps of [runShutdownSteps]. */
class ShutdownSteps internal constructor() {
    internal val steps = mutableListOf<Pair<String, suspend () -> Unit>>()

    /** Adds the step [name], running [action]. */
    fun step(name: String, action: suspend () -> Unit) {
        steps += name to action
    }
}

/**
 * Like [runCatching], but lets the cancellation of the calling coroutine through, so a cancelled
 * caller stops instead of continuing as if a call merely failed. Everything else, including the
 * [kotlinx.coroutines.TimeoutCancellationException] of a `withTimeout` *inside* [block] or a
 * cancelled `Deferred` of somebody else, becomes a [Result.failure].
 */
suspend inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: Exception) {
    rethrowIfCancelled(e)
    Result.failure(e)
}

/**
 * For a `catch (e: Exception)` around suspending code: rethrows when the calling coroutine itself
 * was cancelled (its cancellation must not turn into "the call failed"), returns otherwise.
 */
suspend fun rethrowIfCancelled(e: Exception) {
    if (e is CancellationException) currentCoroutineContext().ensureActive()
}
