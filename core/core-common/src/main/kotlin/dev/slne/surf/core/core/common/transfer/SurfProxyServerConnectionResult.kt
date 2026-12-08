package dev.slne.surf.core.core.common.transfer

import kotlinx.serialization.Serializable

/** Wire form of a transfer answer (internal since 3.1); the API sees [toApi]. */
@Serializable
data class SurfProxyServerConnectionResult(
    val status: Status
) {
    enum class Status {
        ERR_UNKNOWN,
        ALREADY_CONNECTED,
        ALREADY_TRANSFERRING,
        SERVER_NOT_FOUND,

        /** The player is on a standalone server without a proxy, so there is nothing to transfer through. */
        NO_PROXY,
        SUCCESS;
    }

    fun isSuccessful(): Boolean = this.status == Status.SUCCESS
}