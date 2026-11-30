package dev.slne.surf.core.paper.vanish.listener

import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketReceiveEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.protocol.player.DiggingAction
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerInput
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.paper.vanish.service.VanishService
import dev.slne.surf.core.paper.vanish.util.SpectateHotkeys
import dev.slne.surf.core.paper.vanish.util.isVanished
import java.util.*
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player

/**
 * The hotkeys of the spectate mode: sneaking twice teleports back to the watched player, swapping
 * the offhand item watches the next player, and with sneak held the previous one.
 */
object HotkeyListener : PacketListenerAbstract() {
    private val hotkeys = SpectateHotkeys()

    /** Forgets the sneak state of [player], who stopped spectating or left. */
    fun forget(player: UUID) = hotkeys.forget(player)

    override fun onPacketReceive(event: PacketReceiveEvent) {
        val player = event.getPlayer<Player>() ?: return

        if (!player.isVanished) {
            return
        }

        if (!VanishService.isSpectating(player.uniqueId)) {
            return
        }

        when (event.packetType) {
            PacketType.Play.Client.PLAYER_INPUT -> {
                val packet = WrapperPlayClientPlayerInput(event)

                if (hotkeys.onInput(player.uniqueId, packet.isShift, System.currentTimeMillis())) {
                    val current = VanishService.current(player)
                        ?: return player.sendTranslated("vanish.spectate.not-watching")

                    teleportTo(player, current, "vanish.spectate.target-offline", "vanish.spectate.back-at")
                }
            }

            PacketType.Play.Client.PLAYER_DIGGING -> {
                val packet = WrapperPlayClientPlayerDigging(event)

                if (packet.action != DiggingAction.SWAP_ITEM_WITH_OFFHAND) {
                    return
                }

                if (hotkeys.isSneaking(player.uniqueId)) {
                    val previous = VanishService.previous(player)
                        ?: return player.sendTranslated("vanish.spectate.no-previous")

                    teleportTo(player, previous, "vanish.spectate.next-target-offline", "vanish.spectate.watching-again")
                    return
                }

                val next = VanishService.next(player)
                    ?: return player.sendTranslated("vanish.spectate.no-next")

                teleportTo(player, next, "vanish.spectate.next-target-offline", "vanish.spectate.watching")
            }
        }
    }

    private fun teleportTo(player: Player, target: OfflinePlayer, offlineKey: String, successKey: String) {
        val online = target.player ?: return player.sendTranslated(offlineKey)

        player.teleportAsync(online.location)
        player.sendTranslated(successKey, "player" to online.name)
    }
}
