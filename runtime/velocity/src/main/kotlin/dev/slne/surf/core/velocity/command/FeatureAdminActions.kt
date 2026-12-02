package dev.slne.surf.core.velocity.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.core.api.queue.SurfQueueApi
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.velocity.command.argument.surfBackendServerArgument
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.queue.command.QueueMessages
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.settings.command.SettingsCommandMessages
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.queue.config.VelocityQueueConfig
import kotlin.system.measureTimeMillis
import net.kyori.adventure.text.Component

/** The actions of `/surfcorevelocity settings`. */
fun settingsAdminActions() = listOf(
    VelocityAdminAction("refresh", CorePermissions.Settings.ADMIN_REFRESH, "settings.admin.help.refresh-proxy") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { SettingsService.refreshSettings() }
            sender.sendMessage(SettingsCommandMessages.refreshed(sender.language(), SettingsService.settings.size, millis))
        }
    },
    VelocityAdminAction("list", CorePermissions.Settings.ADMIN_LIST, "settings.admin.help.list") {
        anyExecutor { sender, _ ->
            if (SettingsService.settings.isEmpty()) {
                sender.sendTranslated(SettingsCommandMessages.NONE_KEY)
            } else {
                sender.sendMessage(SettingsCommandMessages.list(sender.language(), SettingsService.settingsByDeclaration()))
            }
        }
    },
)

/** An action on the queue of the backend server given as `<server>`. */
private fun queueServerAction(
    name: String,
    permission: String,
    description: String,
    run: suspend (language: String, server: SurfServer) -> Component,
) = VelocityAdminAction(name, permission, description, "<server>") {
    serverArgument()
    anyExecutorSuspend { sender, arguments ->
        val server: SurfServer by arguments
        sender.sendMessage(run(sender.language(), server))
    }
}

private fun CommandAPICommand.serverArgument() = surfBackendServerArgument("server")

/** The actions of `/surfcorevelocity queue`. */
fun queueAdminActions() = listOf(
    VelocityAdminAction("reload", CorePermissions.Queue.ADMIN_RELOAD, "queue.admin.help.reload-proxy") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { VelocityQueueConfig.reload() }
            sender.sendMessage(CommandMessages.configReloaded("queue", millis, sender.language()))
        }
    },
    queueServerAction("pause", CorePermissions.Queue.ADMIN_PAUSE, "queue.admin.help.pause") { language, server ->
        SurfQueueApi.queue(server).pause()
        QueueMessages.queuePaused(language, server.name)
    },
    queueServerAction("resume", CorePermissions.Queue.ADMIN_RESUME, "queue.admin.help.resume") { language, server ->
        SurfQueueApi.queue(server).resume()
        QueueMessages.queueResumed(language, server.name)
    },
    queueServerAction("status", CorePermissions.Queue.ADMIN_STATUS, "queue.admin.help.status") { language, server ->
        QueueMessages.queuePauseStatus(language, server.name, SurfQueueApi.queue(server).isPaused())
    },
)
