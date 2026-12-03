package dev.slne.surf.core.core.client.queue.queue.transfer

/**
 * What became of a queued player's turn; [QueueTransferProcessor] decides from it what happens to
 * the entry and to the queue.
 */
enum class TransferAction {
    DONE,
    PLAYER_NOT_FOUND,
    PLAYER_NOT_CONNECTED_TO_A_SERVER,
    PLAYER_ALREADY_ON_SERVER,
    PLUGIN_CANCELLED_TRANSFER,
    PLAYER_KICKED_FROM_SERVER,

    /** The server is full (`max-players` join gate or a full-server kick): the queue waits, nobody gets a strike. */
    SERVER_FULL,

    /** The server takes nobody right now (`restart`, `maintenance` join gates): the queue waits, nobody gets a strike. */
    SERVER_CLOSED,

    /** The server will not take this player (`whitelist`, `discord-link`, …): removed from the queue with the reason. */
    NOT_ALLOWED,
    PLAYER_ALREADY_CONNECTING,
    SERVER_NOT_FOUND,
    ERROR,
    TIMEOUT
}
