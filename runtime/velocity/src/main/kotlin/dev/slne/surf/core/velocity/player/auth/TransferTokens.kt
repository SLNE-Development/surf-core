package dev.slne.surf.core.velocity.player.auth

import java.security.MessageDigest
import kotlinx.coroutines.CancellationException

/** Hashing and checking of the one-time tokens of proxy transfers, see [AuthenticationService]. */
object TransferTokens {
    fun hash(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    /** Whether [token] (the client's cookie, `null` if it sent none) matches [storedHash]. */
    fun verify(token: ByteArray?, storedHash: ByteArray?): AuthenticationService.Outcome = when {
        token == null -> AuthenticationService.Outcome.NO_COOKIE
        storedHash == null -> AuthenticationService.Outcome.NO_TOKEN
        MessageDigest.isEqual(storedHash, hash(token)) -> AuthenticationService.Outcome.VERIFIED
        else -> AuthenticationService.Outcome.INVALID_TOKEN
    }

    /**
     * Takes a one-time value from the [current] store, else from the [legacy] one (proxies up to
     * v3.0.9, see [AuthenticationService]). Both are always cleared, so a value written in both
     * layouts is used once among the proxies of this version. A failing legacy store is reported to
     * [onLegacyFailure] and counts as empty.
     */
    suspend fun <V : Any> takeOnce(
        current: suspend () -> V?,
        legacy: suspend () -> V?,
        onLegacyFailure: (Exception) -> Unit,
    ): V? {
        val fromCurrent = current()
        val fromLegacy = try {
            legacy()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLegacyFailure(e)
            null
        }
        return fromCurrent ?: fromLegacy
    }
}
