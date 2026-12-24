package dev.slne.surf.core.paper.nametag.listener

import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketListenerPriority
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.TeamMode
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.nametag.service.NametagService
import dev.slne.surf.core.core.client.nametag.service.teamName
import org.bukkit.entity.Player

private val log = logger()

private val noTeamInfo: WrapperPlayServerTeams.ScoreBoardTeamInfo? = null

/**
 * Gives players their nametag back once another plugin's team lets them go.
 *
 * A client keeps a player in one team only. Any other team packet with a player's name, such as the
 * coloured glow of `SurfGlowingApi` (used by the vanish spectate mode) or `/team`, therefore takes the
 * player out of their nametag team, and when that team drops them again the client leaves them without
 * any team: the plain vanilla name, which no nametag update would ever repair, since an update does
 * not change who is in the team.
 *
 * Packets are looked at in the order the client gets them, on the netty thread, and the way back is
 * written in place of the removal. Sending it afterwards could take the player out of a team that got
 * them in between, and the client disconnects when it is told to remove a player from a team they are
 * not in.
 */
object ForeignTeamListener : PacketListenerAbstract(PacketListenerPriority.HIGHEST) {

    override fun onPacketSend(event: PacketSendEvent) {
        if (event.packetType != PacketType.Play.Server.TEAMS || event.isCancelled) return

        val viewer = event.getPlayer<Player>() ?: return
        val packet = read(event) ?: return

        when (packet.teamMode) {
            TeamMode.CREATE, TeamMode.ADD_ENTITIES ->
                NametagService.handleTeamTaken(viewer.uniqueId, viewer.name, packet.teamName, packet.players)

            TeamMode.REMOVE -> {
                val released = NametagService.handleTeamReleased(viewer.uniqueId, viewer.name, packet.teamName, null)
                putBack(event, viewer, released)
            }

            TeamMode.REMOVE_ENTITIES -> {
                val released =
                    NametagService.handleTeamReleased(viewer.uniqueId, viewer.name, packet.teamName, packet.players)
                if (released.isEmpty()) return

                // Joining the nametag team already takes them out of the other one.
                putBack(event, viewer, released)
                event.isCancelled = true

                val others = packet.players - released.toSet()
                if (others.isNotEmpty()) {
                    event.user.writePacketSilently(
                        WrapperPlayServerTeams(packet.teamName, TeamMode.REMOVE_ENTITIES, noTeamInfo, others)
                    )
                }
            }

            else -> Unit
        }
    }

    private fun putBack(event: PacketSendEvent, viewer: Player, players: Collection<String>) {
        for (player in players) {
            event.user.writePacketSilently(
                WrapperPlayServerTeams(teamName(player, viewer.name), TeamMode.ADD_ENTITIES, noTeamInfo, player)
            )
        }
    }

    /**
     * The team packet of [event], read from a copy: a wrapper on the event itself would make
     * PacketEvents encode every team packet of every plugin again.
     */
    private fun read(event: PacketSendEvent): WrapperPlayServerTeams? {
        val copy = event.clone()
        return try {
            WrapperPlayServerTeams(copy)
        } catch (exception: Exception) {
            log.atFine().withCause(exception).log("Ignoring a team packet that cannot be read")
            null
        } finally {
            copy.cleanUp()
        }
    }
}
