package dev.slne.surf.core.paper.discordlink

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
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
        "discord-link.admin.help.enable",
    ) {
        anyExecutorSuspend { sender, _ -> sender.setOnThisServer("enabled", true) }
    },
    PaperAdminAction(
        "disable",
        CorePermissions.DiscordLink.ADMIN_DISABLE,
        "discord-link.admin.help.disable",
    ) {
        anyExecutorSuspend { sender, _ -> sender.setOnThisServer("enabled", false) }
    },
    PaperAdminAction(
        "membership",
        CorePermissions.DiscordLink.ADMIN_MEMBERSHIP,
        "discord-link.admin.help.membership",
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
        "discord-link.admin.help.status",
    ) {
        anyExecutor { sender, _ -> sender.sendStatus() }
    },
)

private suspend fun CommandSender.setOnThisServer(path: String, value: Boolean) {
    val server = ConfigStore.identity.server
    reply(ConfigCommands.set(language(), PaperDiscordLinkFeature.name, "$path $value --server $server", name))
}

private fun CommandSender.sendStatus() {
    val config = discordLinkConfig
    val language = language()
    fun required(required: Boolean) = SurfTranslations.translate(
        language,
        if (required) "discord-link.status.required" else "discord-link.status.not-required",
    )

    sendTranslated(
        "discord-link.status.message",
        "link" to required(config.enabled),
        "membership" to required(config.membershipRequired),
    )
}
