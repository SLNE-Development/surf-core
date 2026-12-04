package dev.slne.surf.core.paper.tab.platform

import com.github.retrooper.packetevents.protocol.player.UserProfile
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate
import com.github.shynixn.mccoroutine.folia.entityDispatcher
import dev.slne.surf.core.core.client.tab.platform.TabPlayer
import dev.slne.surf.core.paper.nametag.util.sendPacket
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.vanish.util.maySee
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player

class PaperTabPlayer(private val player: Player) : TabPlayer {
    override val uuid get() = player.uniqueId
    override val audience get() = player
    override val username: String get() = player.name

    /**
     * The player's display name, as surf-tab used it, so display names set by other plugins
     * (including a prefix they add) show up in the tab list. No LuckPerms prefix is added here.
     */
    override fun baseName(): Component = player.displayName()

    override suspend fun baseNameSnapshot(): Component =
        withContext(plugin.entityDispatcher(player)) { baseName() }

    override suspend fun showTabOrder(order: Int) {
        withContext(plugin.entityDispatcher(player)) {
            // Paper rejects negative orders; surf-tab passed negative LuckPerms weights through,
            // which threw here. Such entries are listed with order 0 instead.
            player.playerListOrder = order.coerceAtLeast(0)
        }
    }

    /** The network vanish rule, plus whatever other plugins hid from this player. */
    override fun canSee(target: TabPlayer): Boolean =
        player.maySee(target.uuid) && (Bukkit.getPlayer(target.uuid)?.let(player::canSee) ?: false)

    override suspend fun showTabEntryOf(target: TabPlayer, name: Component) {
        val profile = UserProfile(target.uuid, "")
        val info = WrapperPlayServerPlayerInfoUpdate.PlayerInfo(profile).apply {
            displayName = name
        }

        player.sendPacket(
            WrapperPlayServerPlayerInfoUpdate(
                WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_DISPLAY_NAME,
                info
            )
        )
    }
}
