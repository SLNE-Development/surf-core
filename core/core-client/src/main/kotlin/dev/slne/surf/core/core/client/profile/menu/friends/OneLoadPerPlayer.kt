package dev.slne.surf.core.core.client.profile.menu.friends

import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Lets every player run one menu load (or menu action that reopens a menu) at a time. A click
 * while the previous one is still loading is ignored, so repeated clicks neither start several
 * loads that open menus over each other later nor send an action twice.
 *
 * A load that never finishes (its coroutine is dropped because the player quit, for example) does
 * not lock the player out: after [maxAge] the next click is handled again.
 *
 * @param nanoTime the clock, replaceable in tests
 */
class OneLoadPerPlayer(
    private val maxAge: Duration = 30.seconds,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    /** One running load; compared by identity, so a load cannot end the load that replaced it. */
    private class Load(val startedAt: Long)

    private val running = ConcurrentHashMap<UUID, Load>()

    /**
     * Runs [block] through [launch] unless a load of [player] is running already.
     *
     * @return whether [block] was launched
     */
    fun launch(player: UUID, launch: (suspend () -> Unit) -> Unit, block: suspend () -> Unit): Boolean {
        val now = nanoTime()
        val load = Load(now)
        var taken = false

        running.compute(player) { _, current ->
            if (current == null || now - current.startedAt >= maxAge.inWholeNanoseconds) {
                taken = true
                load
            } else {
                current
            }
        }
        if (!taken) return false

        try {
            launch {
                try {
                    block()
                } finally {
                    running.remove(player, load)
                }
            }
        } catch (throwable: Throwable) {
            running.remove(player, load)
            throw throwable
        }

        return true
    }

    /** Whether a load of [player] is running. */
    fun isLoading(player: UUID): Boolean =
        running[player]?.let { nanoTime() - it.startedAt < maxAge.inWholeNanoseconds } ?: false

    companion object {
        /** The loads of the friends menus, shared by every menu of the platform. */
        val FRIENDS_MENUS = OneLoadPerPlayer()
    }
}
