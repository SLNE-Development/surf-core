package dev.slne.surf.core.core.common.server.remote

import kotlinx.serialization.Serializable

/** The authentication of a remote console request, see [RemoteRequestAuth]. */
@Serializable
data class RemoteSignature(
    /** Epoch milliseconds the request was signed at. */
    val issuedAt: Long,
    /** Random hex string; a receiver accepts each nonce once. */
    val nonce: String,
    /** HMAC-SHA256 (hex) over kind, target UUID, payload, [issuedAt] and [nonce]. */
    val mac: String,
)
