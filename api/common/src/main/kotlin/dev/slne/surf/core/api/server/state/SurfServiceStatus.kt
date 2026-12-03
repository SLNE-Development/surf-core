package dev.slne.surf.core.api.server.state

/** Health of a server as the surf-core launcher sees it from outside the server process. */
enum class SurfServiceStatus {
    /** The server stopped answering status pings (after several failed pings in a row). */
    UNREACHABLE,

    /** The server process ended with a non-zero exit code without the launcher stopping it. */
    CRASHED,

    /** The server answers status pings again after it was reported [UNREACHABLE]. */
    REACHABLE
}
