package dev.slne.surf.core.paper.join

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.api.paper.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.join.joinRequirementsMessage
import dev.slne.surf.core.core.client.network.NetworkCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.api.SurfCoreApi

/** The actions of `/surfcore join`. */
fun joinAdminActions() = listOf(
    PaperAdminAction(
        "maxplayers",
        CorePermissions.Join.ADMIN_MAX_PLAYERS,
        "join.admin.help.maxplayers",
        "<amount> [server]",
    ) {
        integerArgument("amount", min = 1)
        surfBackendServerArgument("server", optional = true)

        anyExecutor { sender, arguments ->
            val amount = arguments.getUnchecked<Int>("amount")!!
            val server = arguments.getUnchecked<SurfServer>("server") ?: SurfCoreApi.currentServer()

            NetworkCommands.changeMaxPlayers(sender, server, amount)
        }
    },
    PaperAdminAction(
        "requirements",
        CorePermissions.Join.ADMIN_REQUIREMENTS,
        "join.admin.help.requirements",
    ) {
        anyExecutor { sender, _ ->
            sender.sendMessage(joinRequirementsMessage(sender.language(), JoinRequirements.ids, proxy = false))
        }
    },
)
