package dev.slne.surf.core.paper.coroutine

import com.github.shynixn.mccoroutine.folia.asyncDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.bukkit.plugin.Plugin

/*
 * Which thread surf-core's Paper code runs on. `plugin.launch { }` without a context does NOT run
 * on the server thread: it runs on mccoroutine's single "MCCoroutine-<plugin>-MainThread", shared
 * by every feature, so one slow block holds up all others. Pick one of these instead:
 *
 * - [launchIo]: RPC, Redis, database and other waiting work (Bukkit's async pool). The default for
 *   everything that does not touch world or player state.
 * - [FeatureLane.launch]: work of one feature that must stay in order with itself (tab, nametag,
 *   vanish), on a lane of its own instead of the shared thread.
 * - `plugin.entityDispatcher(player)`, `plugin.globalRegionDispatcher`,
 *   `plugin.regionDispatcher(location)`: anything that reads or changes world, entity or player
 *   state (kick, teleport, inventories, visibility), as Folia requires.
 *
 * Every launcher runs in the plugin's coroutine session, so it ends with the plugin.
 */

/** Launches [block] on Bukkit's async pool, for RPC, Redis and other waiting work. */
fun Plugin.launchIo(block: suspend CoroutineScope.() -> Unit): Job = launch(asyncDispatcher, block = block)

/**
 * A single-threaded lane of one feature: its blocks run one at a time and in launch order, but
 * never wait for another feature's work.
 */
class FeatureLane {
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)

    /** Launches [block] on this lane, in the session of [plugin]. */
    fun launch(plugin: Plugin, block: suspend CoroutineScope.() -> Unit): Job =
        plugin.launch(dispatcher, block = block)
}
