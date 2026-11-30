package dev.slne.surf.core.paper.deathmessages

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.inventory.framework.viewFrame
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.deathmessages.command.deathCommand
import dev.slne.surf.core.paper.deathmessages.gui.DeathHistoryView
import dev.slne.surf.core.paper.deathmessages.listeners.PlayerDeathListener

/**
 * The former surf-deathmessages Paper plugin. Its deaths are stored by the microservice
 * (`DeathRpcService`, schema `surf-death-messages`); it no longer opens a database connection.
 */
object PaperDeathMessagesFeature : PaperFeature {
    override val name = "deathmessages"
    override val switchable = true

    override suspend fun onLoad() {
        viewFrame.with(DeathHistoryView)
    }

    override suspend fun onEnable() {
        deathCommand()

        PlayerDeathListener.register()
    }
}

fun SurfComponentBuilder.appendBullet() {
    spacer("-")
    appendSpace()
}
