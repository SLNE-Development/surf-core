package dev.slne.surf.core.core.client.vanish.api

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.util.toObjectSet
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.vanish.SurfVanishApi
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.common.player.PlayerSessionService
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import net.kyori.adventure.util.Services

/**
 * [SurfVanishApi] on every platform, read from the network-wide [VanishedPlayers]: vanishing itself
 * only happens on Paper, but every server and proxy can tell who is vanished. Paper replaces it with
 * its own implementation, which knows its online players first-hand.
 */
@AutoService(SurfVanishApi::class)
class SurfVanishApiClientImpl : SurfVanishApi, Services.Fallback {
    override fun isVanished(uuid: UUID): Boolean = VanishedPlayers.isVanished(uuid)

    override fun vanishedPlayers(): ObjectSet<UUID> = VanishedPlayers.syncMap.snapshot().keys.toObjectSet()

    /** The vanished players whose session is on this server (or, on a proxy, connected through it). */
    override fun onlineVanishedPlayers(): ObjectSet<UUID> {
        val here = SurfCoreApi.getCurrentServerName()
        return VanishedPlayers.syncMap.snapshot().keys
            .filter { uuid ->
                val session = PlayerSessionService.find(uuid) ?: return@filter false
                session.currentServerName == here || session.currentProxyName == here
            }
            .toObjectSet()
    }
}
