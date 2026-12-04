package dev.slne.surf.core.launcher.server

import java.util.concurrent.TimeUnit

/** Stops the server process: a normal stop request first, a kill only after [timeoutSeconds]. */
object ServerStopper {
    enum class Outcome { NOT_RUNNING, STOPPED, KILLED }

    fun stop(process: Process?, timeoutSeconds: Long, log: (String) -> Unit = {}): Outcome {
        if (process == null || !process.isAlive) {
            return Outcome.NOT_RUNNING
        }

        process.destroy()
        val timeout = timeoutSeconds.coerceAtLeast(1)
        if (process.waitFor(timeout, TimeUnit.SECONDS)) {
            return Outcome.STOPPED
        }

        log("Server did not stop within $timeout seconds, killing it")
        process.destroyForcibly()
        process.waitFor(10, TimeUnit.SECONDS)
        return Outcome.KILLED
    }
}
