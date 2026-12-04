package dev.slne.surf.core.launcher.api

object LauncherConstants {
    /** System property the launcher passes (`-DLAUNCHED_BY_CORE`) when the command is `java …`. */
    const val PROPERTY_LAUNCHED_BY_CORE = "LAUNCHED_BY_CORE"

    /** Environment variable the launcher always sets for the server process. */
    const val ENV_LAUNCHED_BY_CORE = "SURF_LAUNCHED_BY_CORE"

    /**
     * Whether this server process was started by the surf-core launcher, which then publishes the
     * server's start event itself (online: see [launcherAnnouncesOnline]). Accepts the environment
     * variable (set for every command, also start scripts) and the system property (older launchers).
     */
    @JvmStatic
    fun isLaunchedByCore(): Boolean =
        System.getProperty(PROPERTY_LAUNCHED_BY_CORE) != null ||
                !System.getenv(ENV_LAUNCHED_BY_CORE).isNullOrBlank()

    /**
     * Whether the launcher publishes this server's online event itself. Only launchers that set
     * [ENV_LAUNCHED_BY_CORE] do so for every platform; older launchers (system property only)
     * announce "online" only at Paper's `For help, type "help"` line, so on Velocity and Minestom
     * the plugin must keep announcing it under them.
     */
    @JvmStatic
    fun launcherAnnouncesOnline(): Boolean = announcesOnline(System.getenv(ENV_LAUNCHED_BY_CORE))

    /** [launcherAnnouncesOnline] for a given value of [ENV_LAUNCHED_BY_CORE]. */
    @JvmStatic
    fun announcesOnline(environmentValue: String?): Boolean = !environmentValue.isNullOrBlank()
}
