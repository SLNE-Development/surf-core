package dev.slne.surf.core.microservice.chat.rpc

/** Storing an ignore; the caller runs it in one transaction. */
object IgnoreCreation {
    /**
     * Stores the ignore and deletes the friend requests between both players; `false`, with nothing
     * written, if the target never joined the network or is already ignored.
     *
     * The clients also resolve names through Mojang, so they can ask for a player the network does
     * not know.
     */
    suspend fun create(
        targetHasJoined: suspend () -> Boolean,
        storeIgnore: suspend () -> Boolean,
        deleteFriendRequests: suspend () -> Unit,
    ): Boolean {
        if (!targetHasJoined() || !storeIgnore()) return false

        deleteFriendRequests()
        return true
    }
}
