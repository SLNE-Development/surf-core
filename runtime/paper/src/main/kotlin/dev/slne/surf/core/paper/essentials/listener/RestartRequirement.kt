package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.paper.essentials.command.minecraft.isRestartJoinBlocked
import net.kyori.adventure.text.Component

/**
 * The `restart` join gate: nobody joins while a `/restart` countdown runs or the server is
 * shutting down for it.
 */
object RestartRequirement : JoinRequirement {
    const val ID = "restart"

    private val restarting = buildText {
        appendDisconnectMessage("DER SERVER WIRD NEU GESTARTET", {
            variableValue("Der Server startet gleich neu.")
        }, {
            spacer("Bitte versuche es nach dem Neustart erneut.")
        })
    }

    override suspend fun check(attempt: JoinAttempt): Component? =
        if (isRestartJoinBlocked()) restarting else null
}
