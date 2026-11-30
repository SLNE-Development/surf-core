package dev.slne.surf.core.velocity.maintenance.command

import com.velocitypowered.api.command.CommandSource
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.maintenance.MaintenanceMessages
import dev.slne.surf.core.velocity.maintenance.MaintenanceMessages.scoped
import dev.slne.surf.core.velocity.maintenance.MaintenanceService
import dev.slne.surf.core.velocity.maintenance.command.argument.durationArgument
import dev.slne.surf.core.velocity.maintenance.command.argument.proxiedServerArgument
import dev.slne.surf.core.velocity.maintenance.proxy
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceKickRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceServerKickRedisEvent
import java.time.Duration
import net.kyori.adventure.text.Component

/**
 * The actions of `/surfcorevelocity maintenance` (formerly the top-level `/maintenance`):
 * `enable [countdown]`, `disable`, `status`, `kick`, `cancel` for the whole network and
 * `server enable|disable|status|kick|cancel <server> [countdown]` for one backend.
 */
fun maintenanceAdminActions() = listOf(
    VelocityAdminAction(
        "enable", CorePermissions.Maintenance.ADMIN_ENABLE, "maintenance.admin.help.enable", "[countdown]",
    ) {
        durationArgument(COUNTDOWN, optional = true)
        anyExecutor { sender, arguments -> enable(sender, null, arguments.countdown) }
    },
    VelocityAdminAction(
        "disable", CorePermissions.Maintenance.ADMIN_DISABLE, "maintenance.admin.help.disable",
    ) {
        anyExecutor { sender, _ -> disable(sender, null) }
    },
    VelocityAdminAction(
        "status", CorePermissions.Maintenance.ADMIN_STATUS, "maintenance.admin.help.status",
    ) {
        anyExecutor { sender, _ -> status(sender, null) }
    },
    VelocityAdminAction(
        "kick", CorePermissions.Maintenance.ADMIN_KICK, "maintenance.admin.help.kick",
    ) {
        anyExecutor { sender, _ -> kick(sender, null) }
    },
    VelocityAdminAction(
        "cancel", CorePermissions.Maintenance.ADMIN_CANCEL, "maintenance.admin.help.cancel",
    ) {
        anyExecutor { sender, _ -> cancel(sender, null) }
    },
    VelocityAdminAction(
        "server", CorePermissions.Maintenance.ADMIN_SERVER,
        "maintenance.admin.help.server", "<enable|disable|status|kick|cancel> <server> [countdown]",
    ) {
        serverSubcommand("enable") {
            durationArgument(COUNTDOWN, optional = true)
            anyExecutor { sender, arguments -> enable(sender, arguments.server, arguments.countdown) }
        }
        serverSubcommand("disable") { anyExecutor { sender, arguments -> disable(sender, arguments.server) } }
        serverSubcommand("status") { anyExecutor { sender, arguments -> status(sender, arguments.server) } }
        serverSubcommand("kick") { anyExecutor { sender, arguments -> kick(sender, arguments.server) } }
        serverSubcommand("cancel") { anyExecutor { sender, arguments -> cancel(sender, arguments.server) } }
    },
)

private const val COUNTDOWN = "countdown"
private const val SERVER = "server"

private val CommandArguments.countdown get() = getUnchecked<Duration>(COUNTDOWN)
private val CommandArguments.server get() = getUnchecked<String>(SERVER)!!

private fun CommandAPICommand.serverSubcommand(name: String, block: CommandAPICommand.() -> Unit) =
    subcommand(name) {
        proxiedServerArgument(SERVER)
        block()
    }

private fun isEnabled(server: String?) =
    if (server == null) MaintenanceService.globalEnabled else MaintenanceService.isServerEnabled(server)

/** Sends `<base>-global` or `<base>-server` (with `{server}`) to this sender. */
private fun CommandSource.reply(base: String, server: String?, vararg placeholders: Pair<String, Any?>) =
    sendTranslated(scoped(base, server), "server" to server, *placeholders)

private fun enable(sender: CommandSource, server: String?, countdown: Duration?) {
    if (server != null && proxy.getServer(server).isEmpty) {
        return sender.sendTranslated("maintenance.enable.server-gone", "server" to server)
    }
    if (isEnabled(server)) {
        return sender.reply("maintenance.enable.already-enabled", server)
    }

    if (countdown == null) {
        if (server == null) MaintenanceService.enableGlobal() else MaintenanceService.enableServer(server)
        return sender.reply("maintenance.enable.enabled", server)
    }

    if (MaintenanceService.hasActiveCountdown(server)) {
        return sender.reply("maintenance.enable.countdown-running", server)
    }

    if (server == null) {
        MaintenanceService.startGlobalCountdown(countdown.seconds) {
            MaintenanceService.enableGlobal()
            MaintenanceService.publish(MaintenanceKickRedisEvent())
        }
    } else {
        MaintenanceService.startServerCountdown(server, countdown.seconds) {
            MaintenanceService.enableServer(server)
            MaintenanceService.publish(MaintenanceServerKickRedisEvent(server))
        }
    }

    sender.reply(
        "maintenance.enable.countdown-started",
        server,
        "time" to MaintenanceMessages.formatTime(sender.language(), countdown.seconds),
    )
}

private fun disable(sender: CommandSource, server: String?) {
    if (!isEnabled(server) && !MaintenanceService.hasActiveCountdown(server)) {
        return sender.reply("maintenance.disable.not-enabled", server)
    }

    if (server == null) MaintenanceService.disableGlobal() else MaintenanceService.disableServer(server)
    sender.reply("maintenance.disable.disabled", server)
}

private fun status(sender: CommandSource, server: String?) {
    val state = sender.translate(if (isEnabled(server)) "maintenance.status.enabled" else "maintenance.status.disabled")
    val countdown = if (MaintenanceService.hasActiveCountdown(server)) {
        sender.translate("maintenance.status.countdown")
    } else {
        Component.empty()
    }

    sender.reply("maintenance.status", server, "state" to state, "countdown" to countdown)
}

private fun kick(sender: CommandSource, server: String?) {
    if (!isEnabled(server)) {
        return sender.reply("maintenance.disable.not-enabled", server)
    }

    MaintenanceService.publish(
        if (server == null) MaintenanceKickRedisEvent() else MaintenanceServerKickRedisEvent(server)
    )

    sender.reply("maintenance.kick.kicked", server)
}

private fun cancel(sender: CommandSource, server: String?) {
    if (!MaintenanceService.hasActiveCountdown(server)) {
        return sender.reply("maintenance.cancel.no-countdown", server)
    }

    MaintenanceService.cancelCountdown(server)
    MaintenanceService.broadcastCancelled(server)

    sender.reply("maintenance.cancel.cancelled", server)
}
