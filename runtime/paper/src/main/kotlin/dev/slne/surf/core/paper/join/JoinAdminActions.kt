package dev.slne.surf.core.paper.join

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.api.paper.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.network.NetworkServerCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction

/** The actions of `/surfcore join`. */
fun joinAdminActions() = listOf(
    PaperAdminAction(
        "maxplayers",
        CorePermissions.Join.ADMIN_MAX_PLAYERS,
        "Setzt die maximale Spieleranzahl eines Servers (ohne Server: dieser)",
        "<amount> [server]",
    ) {
        integerArgument("amount", min = 1)
        surfBackendServerArgument("server", optional = true)

        anyExecutor { sender, arguments ->
            val amount = arguments.getUnchecked<Int>("amount")!!
            val server = arguments.getUnchecked<SurfServer>("server") ?: SurfServer.current()

            NetworkServerCommandHandler.changeMaxPlayers(sender, server, amount)
        }
    },
    PaperAdminAction(
        "requirements",
        CorePermissions.Join.ADMIN_REQUIREMENTS,
        "Zeigt die Beitrittsbedingungen dieses Servers",
    ) {
        anyExecutor { sender, _ ->
            val ids = JoinRequirements.ids
            sender.sendText {
                appendInfoPrefix()
                if (ids.isEmpty()) {
                    info("Auf diesem Server gibt es keine Beitrittsbedingungen.")
                } else {
                    info("Beitrittsbedingungen dieses Servers (in Prüfreihenfolge): ")
                    variableValue(ids.joinToString(", "))
                }
            }
        }
    },
)
