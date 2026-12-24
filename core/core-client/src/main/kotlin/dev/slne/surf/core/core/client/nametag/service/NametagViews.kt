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
 *   for a clan lookup) cannot overwrite a newer one (a permission change that arrived meanwhile);
 * - a player another plugin's team took out of their nametag team and lets go again is put back
 *   ([takenBy], [releasedBy]), since the client itself leaves them without any team.
 *
 * Renders are ordered by a generation taken before the render reads any data (see [NametagService]).
 */
internal class NametagViews {

    private data class Sent(val nametag: Nametag, val config: NametagConfig, val generation: Long)

    /** Everything one viewer holds; guarded by its own monitor. */
    private class Held {
        /** Nametag team name to what the viewer was last sent for it. */
        val teams = HashMap<String, Sent>()

        /**
         * The players who are in another plugin's team on the client of the viewer although the viewer
         * holds their nametag: player name to the name of that team.
         */
        val taken = HashMap<String, String>()
    }

    private val viewers = ConcurrentHashMap<UUID, Held>()

    private fun heldBy(viewer: UUID) = viewers.computeIfAbsent(viewer) { Held() }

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
        val held = heldBy(viewer.uuid)

        synchronized(held) {
            val previous = held.teams[team]
            if (previous != null && previous.generation > generation) return false

            held.teams[team] = Sent(nametag, config, generation)
            if (previous != null && previous.nametag == nametag && previous.config == config) return false

            if (previous == null) {
                held.taken.remove(nametag.playerName)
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
        val held = viewers[viewer.uuid] ?: return false

        synchronized(held) {
            val sent = held.teams.remove(team) ?: return false
            held.taken.remove(sent.nametag.playerName)
            viewer.hideNametag(team)
            return true
        }
    }

    /**
     * [team] of another plugin gets [players] on the client of [viewer], named [viewerName]. A client
     * keeps a name in one team only, so this takes each of them out of the nametag team; the nametag
     * stays gone until that team lets them go ([releasedBy]).
     */
    fun takenBy(team: String, players: Collection<String>, viewer: UUID, viewerName: String) {
        val held = viewers[viewer] ?: return

        synchronized(held) {
            if (team in held.teams) return
            for (player in players) {
                if (teamName(player, viewerName) in held.teams) held.taken[player] = team
            }
        }
    }

    /**
     * [team] of another plugin lets go of [players] on the client of [viewer], named [viewerName], or
     * is removed as a whole ([players] is `null`).
     *
     * @return the players among them whose nametag [viewer] holds, so they have to be put back into
     * their nametag team: the client only drops them from [team] and leaves them without one
     */
    fun releasedBy(team: String, players: Collection<String>?, viewer: UUID, viewerName: String): List<String> {
        val held = viewers[viewer] ?: return emptyList()

        synchronized(held) {
            if (team in held.teams) return emptyList()

            val released = players ?: held.taken.filterValues { it == team }.keys
            return released
                .filter { teamName(it, viewerName) in held.teams }
                .onEach { held.taken.remove(it) }
        }
    }

    /** Whether [viewer] holds [team]. */
    fun holds(viewer: UUID, team: String): Boolean {
        val held = viewers[viewer] ?: return false
        return synchronized(held) { team in held.teams }
    }

    /** Forgets everything [viewer] was sent, because their client is gone. */
    fun forgetViewer(viewer: UUID) {
        viewers.remove(viewer)
    }
}
