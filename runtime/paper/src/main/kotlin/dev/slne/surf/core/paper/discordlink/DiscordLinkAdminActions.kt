package dev.slne.surf.core.paper.discordlink

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.toggleArgument
import kotlin.system.measureTimeMillis
import org.bukkit.command.CommandSender

/**
 * The actions of `/surfcore discord-link` (formerly `/fwhitelist-toggle`). They change
 * `discord-link/config.yml` of this server.
 */
fun discordLinkAdminActions() = listOf(
    PaperAdminAction(
        "enable",
        CorePermissions.DiscordLink.ADMIN_ENABLE,
        "discord-link.admin.help.enable",
    ) {
        anyExecutorSuspend { sender, _ -> sender.update { it.copy(enabled = true) } }
    },
    PaperAdminAction(
        "disable",
        CorePermissions.DiscordLink.ADMIN_DISABLE,
        "discord-link.admin.help.disable",
    ) {
        anyExecutorSuspend { sender, _ -> sender.update { it.copy(enabled = false) } }
    },
    PaperAdminAction(
        "membership",
        CorePermissions.DiscordLink.ADMIN_MEMBERSHIP,
        "discord-link.admin.help.membership",
        "<on|off>",
    ) {
        toggleArgument("state")
        anyExecutorSuspend { sender, arguments ->
            val required = arguments.getUnchecked<Boolean>("state")!!
            sender.update { it.copy(membershipRequired = required) }
        }
    },
    PaperAdminAction(
        "reload",
        CorePermissions.DiscordLink.ADMIN_RELOAD,
        "discord-link.admin.help.reload",
    ) {
        anyExecutorSuspend { sender, _ ->
            var reloaded: Boolean
            val millis = measureTimeMillis { reloaded = DiscordLinkConfigFile.file.reload() }
            if (!reloaded) sender.failReload()
            sender.sendMessage(CommandMessages.configReloaded(PaperDiscordLinkFeature.name, millis, sender.language()))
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

/** Saves [change] and answers with the new state. */
private suspend fun CommandSender.update(change: (DiscordLinkConfig) -> DiscordLinkConfig) {
    if (!DiscordLinkConfigFile.file.update(change)) failReload()
    sendStatus()
}

private fun CommandSender.failReload(): Nothing =
    failCommand(CommandMessages.configReloadFailed(PaperDiscordLinkFeature.name, language = language()))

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
