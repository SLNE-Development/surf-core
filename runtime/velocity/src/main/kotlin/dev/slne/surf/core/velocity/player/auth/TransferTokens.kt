package dev.slne.surf.core.velocity.player.auth

import java.security.MessageDigest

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
}
