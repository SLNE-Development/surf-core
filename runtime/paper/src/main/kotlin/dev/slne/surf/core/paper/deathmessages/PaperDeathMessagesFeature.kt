package dev.slne.surf.core.paper.deathmessages

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.inventory.framework.viewFrame
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.deathmessages.command.deathCommand
import dev.slne.surf.core.paper.deathmessages.database.databaseLoader
import dev.slne.surf.core.paper.deathmessages.gui.DeathHistoryView
import dev.slne.surf.core.paper.deathmessages.listeners.PlayerDeathListener
import dev.slne.surf.core.paper.plugin

/**
 * The former surf-deathmessages Paper plugin. It still opens its own database connection from
 * `deathmessages/database.yml` until its reads and writes move behind RPC.
 */
object PaperDeathMessagesFeature : PaperFeature {
    override val name = "deathmessages"
    override val switchable = true
    override val enabledByDefault = false

    override suspend fun onLoad() {
        viewFrame.with(DeathHistoryView)
    }

    override suspend fun onEnable() {
        deathCommand()

        PlayerDeathListener.register()

        databaseLoader.connect(dataPath)
        databaseLoader.createTables()
    }

    override suspend fun onDisable() {
        databaseLoader.disconnect()
    }
}

fun SurfComponentBuilder.appendBullet() {
    spacer("-")
    appendSpace()
}
