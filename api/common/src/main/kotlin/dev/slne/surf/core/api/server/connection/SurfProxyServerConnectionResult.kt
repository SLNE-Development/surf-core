package dev.slne.surf.core.api.server.connection

import kotlinx.serialization.Serializable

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