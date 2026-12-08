package dev.slne.surf.core.core.client.queue.api

import dev.slne.surf.core.api.SurfRegistration
import dev.slne.surf.core.api.queue.SurfQueueAvailableSlotsProvider

/**
 * The slots providers plugins put in place, newest last, on top of [default]. The newest one is in
 * use; removing one (its plugin was disabled) takes it out wherever it is, so the one below it is
 * used again and a disabled plugin's provider is never called.
 */
class SlotsProviderStack(private val default: SurfQueueAvailableSlotsProvider) {
    /** One push; its identity tells two pushes of the same provider apart. */
    private class Entry(val provider: SurfQueueAvailableSlotsProvider)

    private val stack = ArrayList<Entry>()

    /** The provider in use. */
    val current: SurfQueueAvailableSlotsProvider
        get() = synchronized(stack) { stack.lastOrNull()?.provider ?: default }

    /** Puts [provider] on top; the handle removes exactly this push. */
    fun push(provider: SurfQueueAvailableSlotsProvider): SurfRegistration {
        val entry = Entry(provider)
        synchronized(stack) { stack += entry }
        return SurfRegistration.once { synchronized(stack) { stack.removeIf { it === entry } } }
    }
}
