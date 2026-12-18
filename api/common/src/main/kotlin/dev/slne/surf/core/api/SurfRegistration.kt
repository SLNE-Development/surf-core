package dev.slne.surf.core.api

/**
 * The handle of something a plugin registered with surf-core (a chat processor, a message
 * redirector, a content creator listener, the queue's slots provider). Call [unregister] when the
 * plugin is disabled, so surf-core does not keep calling into it or hold its class loader after a
 * reload. Unregistering twice does nothing. It is an [AutoCloseable] for `use { }` in tests.
 */
public fun interface SurfRegistration : AutoCloseable {
    /** Removes the registration; nothing happens if it was removed already. */
    public fun unregister()

    /** Same as [unregister]. */
    override fun close(): Unit = unregister()

    public companion object {
        /** Runs [action] once, on the first [unregister]; later calls do nothing. */
        @JvmStatic
        public fun once(action: () -> Unit): SurfRegistration {
            val done = java.util.concurrent.atomic.AtomicBoolean()
            return SurfRegistration { if (done.compareAndSet(false, true)) action() }
        }
    }
}
