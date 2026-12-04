package dev.slne.surf.core.paper.vanish.listener

import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketReceiveEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.protocol.player.DiggingAction
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerInput
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.paper.plugin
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

    /**
     * Runs on the netty thread for every packet of every player, so the cheap checks come first:
     * the packet type, then the local spectate set, then the vanish map. The actions themselves
     * (queue, glowing, teleport, messages) run on the player's own thread.
     */
    override fun onPacketReceive(event: PacketReceiveEvent) {
        val packetType = event.packetType
        if (packetType != PacketType.Play.Client.PLAYER_INPUT && packetType != PacketType.Play.Client.PLAYER_DIGGING) {
            return
        }

        val player = event.getPlayer<Player>() ?: return

        if (!VanishService.isSpectating(player.uniqueId) || !player.isVanished) {
            return
        }

        when (packetType) {
            PacketType.Play.Client.PLAYER_INPUT -> {
                val packet = WrapperPlayClientPlayerInput(event)

                if (hotkeys.onInput(player.uniqueId, packet.isShift, System.currentTimeMillis())) {
                    onPlayerThread(player) {
                        val current = VanishService.current(player)
                            ?: return@onPlayerThread player.sendTranslated("vanish.spectate.not-watching")

                        teleportTo(player, current, "vanish.spectate.target-offline", "vanish.spectate.back-at")
                    }
                }
            }

            PacketType.Play.Client.PLAYER_DIGGING -> {
                val packet = WrapperPlayClientPlayerDigging(event)

                if (packet.action != DiggingAction.SWAP_ITEM_WITH_OFFHAND) {
                    return
                }

                val sneaking = hotkeys.isSneaking(player.uniqueId)

                onPlayerThread(player) {
                    if (sneaking) {
                        val previous = VanishService.previous(player)
                            ?: return@onPlayerThread player.sendTranslated("vanish.spectate.no-previous")

                        teleportTo(player, previous, "vanish.spectate.next-target-offline", "vanish.spectate.watching-again")
                        return@onPlayerThread
                    }

                    val next = VanishService.next(player)
                        ?: return@onPlayerThread player.sendTranslated("vanish.spectate.no-next")

                    teleportTo(player, next, "vanish.spectate.next-target-offline", "vanish.spectate.watching")
                }
            }
        }
    }

    private inline fun onPlayerThread(player: Player, crossinline action: () -> Unit) {
        player.scheduler.run(plugin, { action() }, null)
    }

    private fun teleportTo(player: Player, target: OfflinePlayer, offlineKey: String, successKey: String) {
        val online = target.player ?: return player.sendTranslated(offlineKey)

        player.teleportAsync(online.location)
        player.sendTranslated(successKey, "player" to online.name)
    }
}
