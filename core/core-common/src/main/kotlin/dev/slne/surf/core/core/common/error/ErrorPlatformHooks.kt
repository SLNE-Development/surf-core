package dev.slne.surf.core.core.common.error

/**
 * What a platform adds to captures that come from the log, where only the log line is known.
 */
interface ErrorPlatformHooks {
    /** The player [value] stands for, if it is one of the platform's player objects. */
    fun playerOf(value: Any?): ErrorPlayer? = null

    /**
     * The command that was running on [thread] at [timeMillis], for a command failure the server
     * logged without naming the sender (Paper's "Command exception: /…").
     */
    fun runningCommand(thread: String, timeMillis: Long): RunningCommand? = null

    /** Tells [player] the [code] of the command failure they just ran into. */
    fun tellCommandFailure(player: ErrorPlayer, code: String) = Unit

    companion object {
        /** The hooks of this server; set by the platform when it installs error reporting. */
        @Volatile
        var current: ErrorPlatformHooks = object : ErrorPlatformHooks {}
    }
}

/** A command a player ran: who ran it and the command line. */
data class RunningCommand(val player: ErrorPlayer?, val input: String)
