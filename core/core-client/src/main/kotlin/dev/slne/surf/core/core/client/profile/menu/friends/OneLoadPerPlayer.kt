package dev.slne.surf.core.core.client.profile.menu.friends

import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Lets every player run one menu load (or menu action that reopens a menu) at a time. A click
 * while the previous one is still loading is ignored, so repeated clicks neither start several
 * loads that open menus over each other later nor send an action twice.
 */
class OneLoadPerPlayer {
    private val running = ConcurrentHashMap.newKeySet<UUID>()

    /**
     * Runs [block] through [launch] unless a load of [player] is running already.
     *
     * @return whether [block] was launched
     */
    fun launch(player: UUID, launch: (suspend () -> Unit) -> Unit, block: suspend () -> Unit): Boolean {
        if (!running.add(player)) return false

        try {
            launch {
                try {
                    block()
                } finally {
                    running.remove(player)
                }
            }
        } catch (throwable: Throwable) {
            running.remove(player)
            throw throwable
        }

        return true
    }

    /** Whether a load of [player] is running. */
    fun isLoading(player: UUID): Boolean = player in running

    companion object {
        /** The loads of the friends menus, shared by every menu of the platform. */
        val FRIENDS_MENUS = OneLoadPerPlayer()
    }
}
