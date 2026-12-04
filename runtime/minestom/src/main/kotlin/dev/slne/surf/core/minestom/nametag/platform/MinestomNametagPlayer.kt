package dev.slne.surf.core.minestom.nametag.platform

import dev.slne.surf.core.core.client.nametag.Nametag
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import dev.slne.surf.core.core.client.nametag.platform.NametagPlayer
import dev.slne.surf.core.core.client.nametag.service.teamDisplayName
import dev.slne.surf.core.minestom.vanish.MinestomVanishVisibility
import java.util.*
import net.minestom.server.entity.Player
import net.minestom.server.network.packet.server.play.TeamsPacket

class MinestomNametagPlayer(private val player: Player) : NametagPlayer {
    override val uuid: UUID get() = player.uuid
    override val name: String get() = player.username
    override val isOnline: Boolean get() = player.isOnline

    override fun canSee(target: NametagPlayer): Boolean = MinestomVanishVisibility.canSee(player.uuid, target.uuid)

    override fun showNametag(teamName: String, nametag: Nametag, config: NametagConfig) {
        player.sendPacket(
            TeamsPacket(
                teamName,
                TeamsPacket.CreateTeamAction(
                    teamSettings(teamName, nametag, config),
                    listOf(nametag.playerName)
                )
            )
        )
    }

    override fun updateNametag(teamName: String, nametag: Nametag, config: NametagConfig) {
        player.sendPacket(
            TeamsPacket(
                teamName,
                TeamsPacket.UpdateTeamAction(teamSettings(teamName, nametag, config))
            )
        )
    }

    override fun hideNametag(teamName: String) {
        player.sendPacket(TeamsPacket(teamName, TeamsPacket.RemoveTeamAction()))
    }

    private fun teamSettings(
        teamName: String,
        nameTag: Nametag,
        config: NametagConfig
    ) = TeamsPacket.Settings(
        teamDisplayName(teamName),
        nameTag.prefix,
        nameTag.suffix,
        config.nameTagVisibility.toMinestom(),
        config.collisionRule.toMinestom(),
        config.nameColor.toTeamColor(),
        config.optionData.friendlyFlags
    )
}
