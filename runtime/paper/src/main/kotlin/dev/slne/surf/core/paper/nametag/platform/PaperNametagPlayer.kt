package dev.slne.surf.core.paper.nametag.platform

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams
import dev.slne.surf.core.core.client.nametag.Nametag
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import dev.slne.surf.core.core.client.nametag.platform.NametagPlayer
import dev.slne.surf.core.core.client.nametag.service.teamDisplayName
import dev.slne.surf.core.paper.nametag.util.sendPacket
import dev.slne.surf.core.paper.vanish.util.maySee
import java.util.*
import org.bukkit.Bukkit
import org.bukkit.entity.Player

private val nullScoreboardInfo: WrapperPlayServerTeams.ScoreBoardTeamInfo? = null

class PaperNametagPlayer(private val player: Player) : NametagPlayer {
    override val uuid: UUID get() = player.uniqueId
    override val name: String get() = player.name
    override val isOnline: Boolean get() = player.isOnline

    /**
     * The network vanish rule, plus whatever other plugins hid from this player. The rule is asked
     * itself because the nametag work runs after the join event, possibly before a hide took effect.
     */
    override fun canSee(target: NametagPlayer): Boolean =
        player.maySee(target.uuid) && (Bukkit.getPlayer(target.uuid)?.let(player::canSee) ?: true)

    override fun showNametag(teamName: String, nametag: Nametag, config: NametagConfig) {
        player.sendPacket(
            createTeamPacket(
                teamName,
                WrapperPlayServerTeams.TeamMode.CREATE,
                nametag,
                config
            )
        )
    }

    override fun updateNametag(teamName: String, nametag: Nametag, config: NametagConfig) {
        player.sendPacket(
            createTeamPacket(
                teamName,
                WrapperPlayServerTeams.TeamMode.UPDATE,
                nametag,
                config
            )
        )
    }

    override fun hideNametag(teamName: String) {
        player.sendPacket(
            WrapperPlayServerTeams(
                teamName,
                WrapperPlayServerTeams.TeamMode.REMOVE,
                nullScoreboardInfo
            )
        )
    }

    private fun createTeamPacket(
        teamName: String,
        mode: WrapperPlayServerTeams.TeamMode,
        nameTag: Nametag,
        config: NametagConfig
    ) =
        WrapperPlayServerTeams(
            teamName,
            mode,
            WrapperPlayServerTeams.ScoreBoardTeamInfo(
                teamDisplayName(teamName),
                nameTag.prefix,
                nameTag.suffix,
                config.nameTagVisibility.toPacketEvents(),
                config.collisionRule.toPacketEvents(),
                config.nameColor,
                config.optionData.toPacketEvents()
            ),
            nameTag.playerName
        )
}
