package dev.slne.surf.core.velocity.maintenance.command

import com.velocitypowered.api.command.CommandSource
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.maintenance.MaintenanceService
import dev.slne.surf.core.velocity.maintenance.MaintenanceService.broadcastMaintenanceMessage
import dev.slne.surf.core.velocity.maintenance.command.argument.durationArgument
import dev.slne.surf.core.velocity.maintenance.command.argument.proxiedServerArgument
import dev.slne.surf.core.velocity.maintenance.config.MaintenanceConfig
import dev.slne.surf.core.velocity.maintenance.proxy
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceKickRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceServerKickRedisEvent
import dev.slne.surf.core.velocity.maintenance.redisApi
import java.time.Duration
import net.kyori.adventure.text.format.TextDecoration

/**
 * The actions of `/surfcorevelocity maintenance` (formerly the top-level `/maintenance`):
 * `enable [countdown]`, `disable`, `status`, `kick`, `cancel`, `reload` for the whole network and
 * `server enable|disable|status|kick|cancel <server> [countdown]` for one backend.
 */
fun maintenanceAdminActions() = listOf(
    VelocityAdminAction(
        "enable", CorePermissions.Maintenance.ADMIN_ENABLE,
        "Aktiviert den globalen Wartungsmodus (optional nach einem Countdown)", "[countdown]",
    ) {
        durationArgument(COUNTDOWN, optional = true)
        anyExecutor { sender, arguments -> enable(sender, null, arguments.countdown) }
    },
    VelocityAdminAction(
        "disable", CorePermissions.Maintenance.ADMIN_DISABLE, "Deaktiviert den globalen Wartungsmodus",
    ) {
        anyExecutor { sender, _ -> disable(sender, null) }
    },
    VelocityAdminAction(
        "status", CorePermissions.Maintenance.ADMIN_STATUS, "Zeigt den globalen Wartungsmodus",
    ) {
        anyExecutor { sender, _ -> status(sender, null) }
    },
    VelocityAdminAction(
        "kick", CorePermissions.Maintenance.ADMIN_KICK, "Kickt alle Spieler ohne Bypass aus dem Netzwerk",
    ) {
        anyExecutor { sender, _ -> kick(sender, null) }
    },
    VelocityAdminAction(
        "cancel", CorePermissions.Maintenance.ADMIN_CANCEL, "Bricht den globalen Wartungs-Countdown ab",
    ) {
        anyExecutor { sender, _ -> cancel(sender, null) }
    },
    VelocityAdminAction(
        "reload", CorePermissions.Maintenance.ADMIN_RELOAD, "Lädt die Wartungskonfiguration neu",
    ) {
        anyExecutor { sender, _ ->
            MaintenanceConfig.reloadFromFile()
            sender.success("Die Wartungskonfiguration wurde neu geladen.")
        }
    },
    VelocityAdminAction(
        "server", CorePermissions.Maintenance.ADMIN_SERVER,
        "Wartungsmodus eines Servers", "<enable|disable|status|kick|cancel> <server> [countdown]",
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

/** "Der globale Wartungsmodus" or "Der Wartungsmodus für den Server <server>". */
private fun subject(server: String?) =
    if (server == null) "Der globale Wartungsmodus" else "Der Wartungsmodus für den Server $server"

private fun isEnabled(server: String?) =
    if (server == null) MaintenanceService.globalEnabled else MaintenanceService.isServerEnabled(server)

private fun enable(sender: CommandSource, server: String?, countdown: Duration?) {
    if (server != null && proxy.getServer(server).isEmpty) {
        return sender.fail("Der Server $server existiert nicht mehr.")
    }
    if (isEnabled(server)) {
        return sender.fail("${subject(server)} ist bereits aktiviert.")
    }

    if (countdown == null) {
        if (server == null) MaintenanceService.enableGlobal() else MaintenanceService.enableServer(server)
        return sender.success("${subject(server)} wurde aktiviert.")
    }

    if (MaintenanceService.hasActiveCountdown(server)) {
        return sender.fail("Es läuft bereits ein Wartungs-Countdown${forServer(server)}.")
    }

    if (server == null) {
        MaintenanceService.startGlobalCountdown(countdown.seconds) {
            MaintenanceService.enableGlobal()
            @Suppress("DeferredResultUnused")
            redisApi.publishEvent(MaintenanceKickRedisEvent())
        }
    } else {
        MaintenanceService.startServerCountdown(server, countdown.seconds) {
            MaintenanceService.enableServer(server)
            @Suppress("DeferredResultUnused")
            redisApi.publishEvent(MaintenanceServerKickRedisEvent(server))
        }
    }

    sender.success("Der Wartungs-Countdown${forServer(server)} wurde für ${formatTime(countdown)} gestartet.")
}

private fun disable(sender: CommandSource, server: String?) {
    if (!isEnabled(server) && !MaintenanceService.hasActiveCountdown(server)) {
        return sender.fail("${subject(server)} ist nicht aktiviert.")
    }

    if (server == null) MaintenanceService.disableGlobal() else MaintenanceService.disableServer(server)
    sender.success("${subject(server)} wurde deaktiviert.")
}

private fun status(sender: CommandSource, server: String?) {
    sender.sendText {
        appendInfoPrefix()
        info("${subject(server)} ist derzeit ")
        if (isEnabled(server)) error("aktiviert") else success("deaktiviert")
        if (MaintenanceService.hasActiveCountdown(server)) info(" (Countdown läuft)")
        info(".")
    }
}

private fun kick(sender: CommandSource, server: String?) {
    if (!isEnabled(server)) {
        return sender.fail("${subject(server)} ist nicht aktiviert.")
    }

    @Suppress("DeferredResultUnused")
    if (server == null) {
        redisApi.publishEvent(MaintenanceKickRedisEvent())
    } else {
        redisApi.publishEvent(MaintenanceServerKickRedisEvent(server))
    }

    sender.success("Alle Spieler${forServer(server)} ohne Bypass-Berechtigung wurden gekickt.")
}

private fun cancel(sender: CommandSource, server: String?) {
    if (!MaintenanceService.hasActiveCountdown(server)) {
        return sender.fail("Es läuft kein Wartungs-Countdown${forServer(server)}.")
    }

    MaintenanceService.cancelCountdown(server)

    broadcastMaintenanceMessage {
        error("⚠ WARTUNGSARBEITEN", TextDecoration.BOLD)
        appendSpace()
        darkSpacer("|")
        appendSpace()
        if (server == null) {
            white("Die Wartungsarbeiten wurden abgebrochen.")
        } else {
            white("Der Wartungs-Countdown für den Server ")
            variableValue(server)
            white(" wurde abgebrochen.")
        }
    }

    sender.success("Der Wartungs-Countdown${forServer(server)} wurde abgebrochen.")
}

private fun forServer(server: String?) = if (server == null) "" else " für den Server $server"

private fun CommandSource.success(message: String) = sendText {
    appendSuccessPrefix()
    success(message)
}

private fun CommandSource.fail(message: String) = sendText {
    appendErrorPrefix()
    error(message)
}

private fun formatTime(duration: Duration): String {
    val hours = duration.toHours()
    val minutes = duration.toMinutesPart().toLong()
    val secs = duration.toSecondsPart().toLong()

    fun unit(value: Long, singular: String, plural: String) =
        if (value == 1L) "$value $singular" else "$value $plural"

    return buildString {
        if (hours > 0) append("${unit(hours, "Stunde", "Stunden")} ")
        if (minutes > 0) append("${unit(minutes, "Minute", "Minuten")} ")
        if (secs > 0 || (hours == 0L && minutes == 0L)) {
            append(unit(secs, "Sekunde", "Sekunden"))
        }
    }.trim()
}
