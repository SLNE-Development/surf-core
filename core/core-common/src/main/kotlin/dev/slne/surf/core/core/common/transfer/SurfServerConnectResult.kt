package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.api.core.serializer.adventure.component.SerializableComponent
import kotlinx.serialization.Serializable

/**
 * The outcome of moving a player to a backend server: wire form of the transfer answer, internal
 * since 3.1 (the API sees [toApi]).
 *
 * @property velocityMessage why the connection failed, if the proxy knows a reason (the backend's
 *   kick message, or the refusal of a join gate)
 * @property deniedBy the id of the join requirement that refused the connection
 *   ([status] is [Status.CONNECTION_CANCELLED]), e.g. `max-players`, `whitelist`, `restart` or
 *   `maintenance`; `null` when no join gate refused it
 */
@Serializable
data class SurfServerConnectResult(
    val status: Status,
    val velocityMessage: SerializableComponent?,
    val deniedBy: String? = null,
) {
    /** Binary compatibility with callers compiled before [deniedBy] existed. */
    constructor(status: Status, velocityMessage: SerializableComponent?) : this(status, velocityMessage, null)

    enum class Status {
        SERVER_NOT_FOUND,
        ALREADY_CONNECTED,

        /** Cancelled on the proxy, by a join gate (see [deniedBy]) or another plugin. */
        CONNECTION_CANCELLED,
        CONNECTION_IN_PROGRESS,
        SERVER_DISCONNECTED,
        UNKNOWN_ERROR,

        /** The player is on a standalone server without a proxy, which cannot switch servers. */
        NO_PROXY,
        SUCCESS;
    }

    fun isSuccessful(): Boolean = this.status == Status.SUCCESS
}
