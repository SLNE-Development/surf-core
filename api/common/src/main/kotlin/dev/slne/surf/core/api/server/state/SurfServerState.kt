package dev.slne.surf.core.api.server.state

/**
 * The lifecycle state of a server in the registry. New states may be added in a minor release:
 * a `when` over it needs an `else` branch.
 */
public enum class SurfServerState {
    /** Registered, still loading; players are not sent here yet. */
    STARTING,

    /** Running and accepting players. */
    RUNNING,

    /** Shutting down. */
    STOPPING,
}
