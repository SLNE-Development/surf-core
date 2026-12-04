package dev.slne.surf.core.core.client.nametag.service

import dev.slne.surf.core.api.nametag.nametag.Nametag
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import dev.slne.surf.core.core.client.nametag.platform.NametagPlayer
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * What every viewer was last sent for each nametag team, so that the team packets follow the state
 * instead of the order in which events arrive:
 *
 * - a team the viewer does not have yet is created, one they have is updated, so an update can never
 *   reach a viewer before the team exists;
 * - an unchanged nametag is not sent again;
 * - a render older than the one a viewer already got is dropped, so a slow render (a join waiting
 *   for a clan lookup) cannot overwrite a newer one (a permission change that arrived meanwhile).
 *
 * Renders are ordered by a generation taken before the render reads any data (see [NametagService]).
 */
internal class NametagViews {

    private data class Sent(val nametag: Nametag, val config: NametagConfig, val generation: Long)

    /** Per viewer: team name to what that viewer holds. */
    private val viewers = ConcurrentHashMap<UUID, MutableMap<String, Sent>>()

    private fun teamsOf(viewer: UUID) = viewers.computeIfAbsent(viewer) { HashMap() }

    /**
     * Brings [team] of [viewer] to [nametag] rendered with [config], as of [generation]: creates the
     * team if the viewer does not have it, updates it if it differs, and does nothing if it is
     * unchanged or the viewer already holds a newer render. Nothing is sent to, or remembered for, a
     * viewer who is no longer online.
     *
     * @return whether a packet was sent
     */
    fun show(viewer: NametagPlayer, team: String, nametag: Nametag, config: NametagConfig, generation: Long): Boolean {
        if (!viewer.isOnline) return false
        val teams = teamsOf(viewer.uuid)

        synchronized(teams) {
            val previous = teams[team]
            if (previous != null && previous.generation > generation) return false

            teams[team] = Sent(nametag, config, generation)
            if (previous != null && previous.nametag == nametag && previous.config == config) return false

            if (previous == null) {
                viewer.showNametag(team, nametag, config)
            } else {
                viewer.updateNametag(team, nametag, config)
            }
            return true
        }
    }

    /**
     * [show]s the nametag of [player] to [viewer] under [teamName] of the two, unless [viewer] may not
     * see [player] ([NametagPlayer.canSee], e.g. [player] is vanished): then nothing is sent, not even
     * the team name, which contains [player]'s name. Once [viewer] may see [player] again, the platform
     * sends it through [NametagService.handleJoin].
     *
     * @return whether a packet was sent
     */
    fun showIfVisible(
        viewer: NametagPlayer,
        player: NametagPlayer,
        nametag: Nametag,
        config: NametagConfig,
        generation: Long,
    ): Boolean {
        if (viewer.uuid != player.uuid && !viewer.canSee(player)) return false
        return show(viewer, teamName(player.name, viewer.name), nametag, config, generation)
    }

    /**
     * Removes [team] from [viewer] if they hold it.
     *
     * @return whether a packet was sent
     */
    fun hide(viewer: NametagPlayer, team: String): Boolean {
        val teams = viewers[viewer.uuid] ?: return false

        synchronized(teams) {
            if (teams.remove(team) == null) return false
            viewer.hideNametag(team)
            return true
        }
    }

    /** Whether [viewer] holds [team]. */
    fun holds(viewer: UUID, team: String): Boolean {
        val teams = viewers[viewer] ?: return false
        return synchronized(teams) { team in teams }
    }

    /** Forgets everything [viewer] was sent, because their client is gone. */
    fun forgetViewer(viewer: UUID) {
        viewers.remove(viewer)
    }
}
