package dev.slne.surf.core.core.client.admin

import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.redis.SurfPlayerResyncRedisEvent
import net.kyori.adventure.audience.Audience

/** The actions of `/surfcore core …` shared by Paper and Minestom. */
object CoreAdminCommands {
    /** Clears this server's player sessions and asks every server to resynchronise its players. */
    fun clearPlayerCache(audience: Audience) {
        PlayerSessionService.clear()
        audience.sendTranslated("core.admin.player-cache-cleared")
        CoreInstance.redisApi.publishEvent(SurfPlayerResyncRedisEvent)
        audience.sendTranslated("core.admin.player-resync")
    }

    /** Tells [audience] that the server configuration was read again. */
    fun configReloaded(audience: Audience) = audience.sendTranslated("core.admin.reloaded")
}
