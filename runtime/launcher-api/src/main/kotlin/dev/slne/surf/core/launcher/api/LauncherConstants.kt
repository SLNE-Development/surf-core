package dev.slne.surf.core.launcher.api

object LauncherConstants {
    /** System property the launcher passes (`-DLAUNCHED_BY_CORE`) when the command is `java …`. */
    const val PROPERTY_LAUNCHED_BY_CORE = "LAUNCHED_BY_CORE"

    /** Environment variable the launcher always sets for the server process. */
    const val ENV_LAUNCHED_BY_CORE = "SURF_LAUNCHED_BY_CORE"

    /**
     * Whether this server process was started by the surf-core launcher, which then publishes the
     * server's start and online events itself. Accepts the environment variable (set for every
     * command, also start scripts) and the system property (older launchers).
     */
    @JvmStatic
    fun isLaunchedByCore(): Boolean =
        System.getProperty(PROPERTY_LAUNCHED_BY_CORE) != null ||
                !System.getenv(ENV_LAUNCHED_BY_CORE).isNullOrBlank()
}
