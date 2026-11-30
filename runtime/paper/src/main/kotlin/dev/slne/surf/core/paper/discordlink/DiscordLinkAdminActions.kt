package dev.slne.surf.core.paper.discordlink

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.client.config.ConfigCommands
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.reply
import dev.slne.surf.core.paper.command.toggleArgument
import org.bukkit.command.CommandSender

/**
 * The actions of `/surfcore discord-link` (formerly `/fwhitelist-toggle`). They write the config
 * store entries of this server (`server:<name>`), like `/surfcore config set discord-link … --server`.
 */
fun discordLinkAdminActions() = listOf(
    PaperAdminAction(
        "enable",
        CorePermissions.DiscordLink.ADMIN_ENABLE,
        "Verlangt auf diesem Server einen verknüpften Discord Account",
    ) {
        anyExecutorSuspend { sender, _ -> sender.setOnThisServer("enabled", true) }
    },
    PaperAdminAction(
        "disable",
        CorePermissions.DiscordLink.ADMIN_DISABLE,
        "Hebt die Discord-Verknüpfungspflicht auf diesem Server auf",
    ) {
        anyExecutorSuspend { sender, _ -> sender.setOnThisServer("enabled", false) }
    },
    PaperAdminAction(
        "membership",
        CorePermissions.DiscordLink.ADMIN_MEMBERSHIP,
        "Verlangt zusätzlich die Mitgliedschaft auf unserem Discord Server",
        "<on|off>",
    ) {
        toggleArgument("state")
        anyExecutorSuspend { sender, arguments ->
            sender.setOnThisServer("membershipRequired", arguments.getUnchecked<Boolean>("state")!!)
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

private suspend fun CommandSender.setOnThisServer(path: String, value: Boolean) {
    val server = ConfigStore.identity.server
    reply(ConfigCommands.set(PaperDiscordLinkFeature.name, "$path $value --server $server", name))
}

private fun CommandSender.sendStatus() {
    val config = discordLinkConfig
    sendText {
        appendInfoPrefix()
        info("Discord-Verknüpfung auf diesem Server: ")
        if (config.enabled) success("verlangt") else error("nicht verlangt")
        info(", Discord-Mitgliedschaft: ")
        if (config.membershipRequired) success("verlangt") else error("nicht verlangt")
        info(".")
    }
}
