package dev.slne.surf.core.core.common.error

/**
 * `Thread.setDefaultUncaughtExceptionHandler`, **chained, not replaced** (tickscope's
 * `UncaughtHandler`): the handler installed before ours still runs and prints the crash the
 * operator reads.
 */
class ChainedUncaughtHandler(private val sink: (Thread, Throwable) -> Unit) {
    private var previous: Thread.UncaughtExceptionHandler? = null
    private var ours: Thread.UncaughtExceptionHandler? = null

    @Synchronized
    fun install() {
        // A second install would chain our handler to itself and report everything twice.
        if (ours != null) return
        val before = Thread.getDefaultUncaughtExceptionHandler()
        previous = before

        val handler = Thread.UncaughtExceptionHandler { thread, throwable ->
            // Ours first, unlike tickscope: the previous handler usually logs the crash, and the
            // log appender would otherwise report it first as a plain log line. Reporting only
            // queues the event, so theirs is not delayed noticeably. A throwable whose own
            // getMessage()/getCause() throws must not become our crash.
            runCatching { sink(thread, throwable) }
            // Their failure is not ours to inherit.
            runCatching {
                if (before != null) {
                    before.uncaughtException(thread, throwable)
                } else {
                    // What the JVM prints when there is no default handler. Not via the thread
                    // group: it would call the default handler (us) again.
                    System.err.print("Exception in thread \"${thread.name}\" ")
                    throwable.printStackTrace(System.err)
                }
            }
        }
        ours = handler
        Thread.setDefaultUncaughtExceptionHandler(handler)
    }

    /**
     * Only if we are still the installed handler: a plugin that installed its own after us must
     * not be unregistered by our shutdown.
     */
    @Synchronized
    fun restore() {
        val handler = ours ?: return
        ours = null
        if (Thread.getDefaultUncaughtExceptionHandler() === handler) {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
        previous = null
    }
}
