package dev.slne.surf.core.paper.discordlink

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.toggleArgument
import org.bukkit.command.CommandSender

/** The actions of `/surfcore discord-link` (formerly `/fwhitelist-toggle`). */
fun discordLinkAdminActions() = listOf(
    PaperAdminAction(
        "enable",
        CorePermissions.DiscordLink.ADMIN_ENABLE,
        "Verlangt auf diesem Server einen verknüpften Discord Account",
    ) {
        anyExecutor { sender, _ ->
            DiscordLinkConfig.edit { enabled = true }
            sender.sendStatus()
        }
    },
    PaperAdminAction(
        "disable",
        CorePermissions.DiscordLink.ADMIN_DISABLE,
        "Hebt die Discord-Verknüpfungspflicht auf diesem Server auf",
    ) {
        anyExecutor { sender, _ ->
            DiscordLinkConfig.edit { enabled = false }
            sender.sendStatus()
        }
    },
    PaperAdminAction(
        "membership",
        CorePermissions.DiscordLink.ADMIN_MEMBERSHIP,
        "Verlangt zusätzlich die Mitgliedschaft auf unserem Discord Server",
        "<on|off>",
    ) {
        toggleArgument("state")
        anyExecutor { sender, arguments ->
            val state = arguments.getUnchecked<Boolean>("state")!!
            DiscordLinkConfig.edit { membershipRequired = state }
            sender.sendStatus()
        }
    },
    PaperAdminAction(
        "status",
        CorePermissions.DiscordLink.ADMIN_STATUS,
        "Zeigt, ob die Discord-Verknüpfung hier verlangt wird",
    ) {
        anyExecutor { sender, _ -> sender.sendStatus() }
    },
)

private fun CommandSender.sendStatus() {
    val config = DiscordLinkConfig.getConfig()
    sendText {
        appendInfoPrefix()
        info("Discord-Verknüpfung auf diesem Server: ")
        if (config.enabled) success("verlangt") else error("nicht verlangt")
        info(", Discord-Mitgliedschaft: ")
        if (config.membershipRequired) success("verlangt") else error("nicht verlangt")
        info(".")
    }
}
