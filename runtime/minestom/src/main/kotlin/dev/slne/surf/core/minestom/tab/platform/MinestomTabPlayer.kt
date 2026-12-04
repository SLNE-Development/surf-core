package dev.slne.surf.core.minestom.tab.platform

import dev.slne.surf.api.minestom.coroutine.withEntity
import dev.slne.surf.core.core.client.tab.platform.TabPlayer
import dev.slne.surf.core.core.client.util.prefixedName
import dev.slne.surf.core.minestom.vanish.MinestomVanishVisibility
import net.kyori.adventure.text.Component
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket
import java.util.*

class MinestomTabPlayer(private val player: Player) : TabPlayer {
    override val uuid: UUID get() = player.uuid
    override val audience get() = player
    override val username: String get() = player.username

    override fun baseName(): Component = prefixedName(player.uuid, player.username)

    override suspend fun baseNameSnapshot(): Component = player.withEntity { baseName() }

    override suspend fun showTabOrder(order: Int) {
        player.withEntity { it.listOrder = order }
    }

    /** Whether [target] is shown to this player, see [MinestomVanishVisibility]. */
    override fun canSee(target: TabPlayer): Boolean = MinestomVanishVisibility.canSee(player.uuid, target.uuid)

    override suspend fun showTabEntryOf(target: TabPlayer, name: Component) {
        player.sendPacket(
            PlayerInfoUpdatePacket(
                PlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
                PlayerInfoUpdatePacket.Entry(
                    target.uuid, "", emptyList(), false, 0, GameMode.SURVIVAL, name, null, 0, false
                )
            )
        )
    }
}
