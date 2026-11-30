package dev.slne.surf.core.paper.whitelist

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.whitelist.command.whitelistToggleCommand
import dev.slne.surf.core.paper.whitelist.database.DatabaseService
import dev.slne.surf.core.paper.whitelist.listener.PlayerAsyncLoginListener
import dev.slne.surf.core.paper.whitelist.redis.RedisService

/**
 * The former surf-whitelist (surf-freebuild-whitelist) Paper plugin: players need a linked
 * Discord account (and membership on the Discord server) to join. Off by default, it was only
 * installed on the survival servers. It still opens its own database and Redis connection.
 */
object PaperWhitelistFeature : PaperFeature {
    override val name = "whitelist"
    override val switchable = true
    override val enabledByDefault = false

    override suspend fun onEnable() {
        PlayerAsyncLoginListener.register()

        DatabaseService.connect(dataPath)
        RedisService.connect()

        whitelistToggleCommand()
    }

    override suspend fun onDisable() {
        DatabaseService.disconnect()
        RedisService.disconnect()
    }
}
