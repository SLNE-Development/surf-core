package dev.slne.surf.core.core.client.admin

import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.player.redis.SurfPlayerResyncRedisEvent
import net.kyori.adventure.audience.Audience

/** The actions of `/surfcore core …` shared by Paper and Minestom. */
object CoreAdminCommands {
    /**
     * Asks every proxy to resynchronise the sessions of its players (`clearplayercache`). It no
     * longer clears anything: the session map is shared by the whole network, and clearing it
     * logged every player out everywhere with nothing to recreate the sessions.
     */
    fun clearPlayerCache(audience: Audience) {
        CoreInstance.redisApi.publishEvent(SurfPlayerResyncRedisEvent)
        audience.sendTranslated("core.admin.player-resync")
    }

    /**
     * `reload`: `config.yml` is this server's identity and only read at start, so this only tells
     * [audience] which of its fields ([changed]) take effect with the next restart.
     */
    fun identityChecked(audience: Audience, changed: List<String>) {
        if (changed.isEmpty()) {
            audience.sendTranslated("core.admin.reload-unchanged")
        } else {
            audience.sendTranslated("core.admin.reload-restart-required", "fields" to changed.joinToString(", "))
        }
    }
}
