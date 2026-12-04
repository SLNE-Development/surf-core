package dev.slne.surf.core.velocity.core

import dev.slne.surf.core.core.client.command.CONFIRMATION_LIFETIME
import com.velocitypowered.api.proxy.Player
import dev.slne.surf.api.core.util.logger
import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.proxy.ConsoleCommandSource
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.multiLiteralArgument
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.jorel.commandapi.kotlindsl.textArgument
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.clickRunsCommand
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.velocity.command.argument.playerArgument
import dev.slne.surf.core.api.velocity.command.argument.surfServerArgument
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translatedConfirmation
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.nameOrUuid
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.launcher.api.LauncherConstants
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.command.anyExecutorSuspend
import dev.slne.surf.core.velocity.command.playerExecutorSuspend
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.server.VelocityRedisListener
import java.time.Duration
import java.time.OffsetDateTime
import kotlin.jvm.optionals.getOrElse
import kotlin.time.toKotlinDuration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

private val sudoLog = logger()

/** Width of the `*----name----*` frame of the player and service info. */
private const val FRAME_WIDTH = 30

/**
 * The actions of `/surfcorevelocity core`, the former Velocity `/core` command: the version, the
 * service status messages, and lookups and actions on the players and services of the network.
 */
fun coreAdminActions(): List<VelocityAdminAction> = listOf(
    VelocityAdminAction("version", CorePermissions.Core.ADMIN_VERSION, "core.admin.help.version") {
        anyExecutor { source, _ ->
            val version = plugin.container.description.version.getOrElse { "#Unknown" }
            val proxyVersion = plugin.proxy.version
            val message = source.translate(
                "core.version.running",
                "version" to version,
                "platform" to proxyVersion.name,
                "platform-version" to proxyVersion.version,
                "vendor" to proxyVersion.vendor,
            )

            source.sendMessage(
                if (LauncherConstants.isLaunchedByCore()) {
                    message.append(source.translate("core.version.launched"))
                } else {
                    message
                }
            )
        }
    },

    VelocityAdminAction("statusmessages", CorePermissions.Core.ADMIN_STATUS_MESSAGES, "core.admin.help.statusmessages") {
        playerExecutor { player, _ ->
            val ignoring = player.uniqueId in VelocityRedisListener.ignoringPlayers
            if (ignoring) {
                VelocityRedisListener.ignoringPlayers.remove(player.uniqueId)
                player.sendTranslated("core.status-messages.enabled")
            } else {
                VelocityRedisListener.ignoringPlayers.add(player.uniqueId)
                player.sendTranslated("core.status-messages.disabled")
            }
        }
    },

    VelocityAdminAction("players", CorePermissions.Core.ADMIN_PLAYERS, "core.admin.help.players") {
        anyExecutor { source, _ -> listPlayers(source) }
    },

    VelocityAdminAction(
        "player",
        CorePermissions.Core.ADMIN_PLAYER,
        "core.admin.help.player",
        "find|info <player> | notify <player> <message> [--moderation|--system|--warn]",
    ) {
        subcommand("find") {
            playerArgument("player")
            anyExecutor { source, args ->
                val player: SurfPlayer by args
                findPlayer(source, player)
            }
        }
        subcommand("info") {
            playerArgument("player")
            anyExecutor { source, args ->
                val player: SurfPlayer by args
                playerInfo(source, player)
            }
        }
        subcommand("notify") {
            playerArgument("player")
            textArgument("message")
            multiLiteralArgument("prefix", "--moderation", "--system", "--warn", optional = true)
            anyExecutor { source, args ->
                val player: SurfPlayer by args
                val message: String by args
                val prefix: String? by args
                notifyPlayer(source, player, message, prefix)
            }
        }
    },

    VelocityAdminAction("services", CorePermissions.Core.ADMIN_SERVICES, "core.admin.help.services") {
        anyExecutor { source, _ -> listServices(source) }
    },

    VelocityAdminAction(
        "service",
        CorePermissions.Core.ADMIN_SERVICE,
        "core.admin.help.service",
        "info|shutdown|sudo <service> [reason|command]",
    ) {
        subcommand("info") {
            surfServerArgument("service")
            anyExecutor { source, args ->
                val service: CommonSurfServer by args
                serviceInfo(source, service)
            }
        }
        subcommand("shutdown") {
            surfServerArgument("service")
            textArgument("reason", optional = true)
            anyExecutorSuspend { source, args ->
                val service: CommonSurfServer by args
                val reason: String? by args
                shutdownService(source, service, reason)
            }
        }
        subcommand("sudo") {
            // Runs anything as the backend's console: its own node on top of `service`.
            withPermission(CorePermissions.Core.ADMIN_SERVICE_SUDO)
            surfServerArgument("service")
            textArgument("command")
            playerExecutorSuspend { player, args ->
                val service: CommonSurfServer by args
                val command: String by args
                sudo(player, service, command)
            }
        }
    },
)

private fun CommandSource.translate(key: String, vararg placeholders: Pair<String, Any?>): Component =
    SurfTranslations.translate(language(), key, *placeholders)

private fun unknown(language: String) = SurfTranslations.translator.raw("common.server.unknown", language)

/** `*----` and `----*` around [name], `FRAME_WIDTH` wide in total. */
private fun frameLine(name: String) = "-".repeat((FRAME_WIDTH - name.length).coerceAtLeast(0) / 2)

private fun listPlayers(source: CommandSource) {
    val sessions = PlayerSessionService.sessions.toList()
    if (sessions.isEmpty()) {
        source.sendTranslated("core.players.empty")
        return
    }

    val language = source.language()
    val names = buildText {
        appendCollection(sessions) { session ->
            buildText {
                variableValue(session.name)
                clickRunsCommand("/surfcorevelocity core player find ${session.name}")
                hoverEvent(
                    SurfTranslations.translate(
                        language, "core.players.entry-hover",
                        "server" to (session.currentServerName ?: unknown(language)),
                        "proxy" to (session.currentProxyName ?: unknown(language)),
                    )
                )
            }
        }
    }
    source.sendTranslated("core.players.list", "count" to sessions.size, "players" to names)
}

private fun findPlayer(source: CommandSource, target: SurfPlayer) {
    val language = source.language()
    val name = target.nameOrUuid()
    val teleport = SurfTranslations.translate(language, "core.player.teleport-button")
        .clickEvent(ClickEvent.runCommand("/surfcore network teleport $name"))
        .hoverEvent(SurfTranslations.translate(language, "core.player.teleport-hover", "player" to name))

    source.sendTranslated(
        "core.player.find",
        "player" to name,
        "server" to (target.currentServer?.name ?: unknown(language)),
        "proxy" to (target.currentProxy?.name ?: unknown(language)),
        "teleport" to teleport,
    )
}

private fun playerInfo(source: CommandSource, target: SurfPlayer) {
    val language = source.language()
    val session = PlayerSessionService.find(target.uuid)
    val name = session?.name ?: target.nameOrUuid()
    val transferred = session?.transferred ?: false

    source.sendTranslated(
        "core.player.info",
        "line" to frameLine(name),
        "footer" to "-".repeat(FRAME_WIDTH),
        "player" to name,
        "uuid" to target.uuid.toString(),
        "name" to (session?.name ?: unknown(language)),
        "server" to (session?.currentServerName ?: unknown(language)),
        "proxy" to (session?.currentProxyName ?: unknown(language)),
        "first-seen" to (session?.firstSeen?.formatDateTime(language) ?: unknown(language)),
        "transferred" to SurfTranslations.translator.raw(if (transferred) "core.player.yes" else "core.player.no", language),
        "ip" to (session?.ipAddress ?: unknown(language)),
    )
}

private fun notifyPlayer(source: CommandSource, target: SurfPlayer, message: String, prefix: String?) {
    val prefixKey = when (prefix) {
        "--moderation" -> "core.notify.prefix-moderation"
        "--system" -> "core.notify.prefix-system"
        "--warn" -> "core.notify.prefix-warn"
        else -> null
    }
    val language = SurfTranslations.language(target.uuid)
    target.sendText(
        SurfTranslations.translate(
            language, "core.notify.message",
            "prefix" to (prefixKey?.let { SurfTranslations.translate(language, it) } ?: Component.empty()),
            "message" to miniMessage.deserialize(message),
        )
    )
    source.sendTranslated("core.notify.sent")
}

private fun listServices(source: CommandSource) {
    val services = SurfServerService.servers
    if (services.isEmpty()) {
        source.sendTranslated("core.services.empty")
        return
    }

    val language = source.language()
    val playerCounts = PlayerSessionService.countsByServer()
    val names = buildText {
        appendCollection(services) { service ->
            buildText {
                variableValue(service.displayName)
                clickRunsCommand("/surfcorevelocity core service info ${service.name}")
                hoverEvent(
                    SurfTranslations.translate(
                        language, "core.services.entry-hover",
                        "id" to service.uuid.toString(),
                        "players" to playerCounts.getInt(service.name),
                        "max" to service.maxPlayers,
                    )
                )
            }
        }
    }
    source.sendTranslated("core.services.list", "count" to services.size, "services" to names)
}

private fun serviceInfo(source: CommandSource, service: CommonSurfServer) {
    val language = source.language()
    val uptime = CommonComponents.formatTime(
        Duration.between(service.startedAt, OffsetDateTime.now()).toKotlinDuration(),
        showSeconds = true,
        shortForms = false,
    )

    source.sendTranslated(
        "core.service.info",
        "line" to frameLine(service.name),
        "footer" to "-".repeat(FRAME_WIDTH),
        "server" to service.name,
        "id" to service.uuid.toString(),
        "display-name" to service.displayName,
        "category" to service.category,
        "type" to SurfTranslations.translator.raw(
            if (service.isProxy()) "core.service.type-proxy" else "core.service.type-backend", language
        ),
        "state" to service.state.toString(),
        "players" to service.getPlayerCount(),
        "max" to service.maxPlayers,
        "uptime" to uptime,
    )
}

/**
 * Shuts [service] down; from a player while more than five players are on it, only after they
 * confirmed with the button.
 */
private suspend fun shutdownService(source: CommandSource, service: CommonSurfServer, reason: String?) {
    if (source is ConsoleCommandSource || service.getPlayerCount() <= 5) {
        performShutdown(source, service, reason)
        return
    }

    val language = source.language()
    source.sendMessage(
        translatedConfirmation(
            language,
            SurfTranslations.translate(
                language, "core.service.shutdown-confirm",
                "server" to service.name, "count" to service.getPlayerCount(),
            ),
            SurfTranslations.translator.raw("core.service.shutdown-warning", language),
            // Valid as long as every other confirmation button (it used Adventure's default).
            ClickEvent.callback({ plugin.container.launch { performShutdown(source, service, reason) } }) {
                it.lifetime(CONFIRMATION_LIFETIME)
            },
        )
    )
}

private suspend fun performShutdown(source: CommandSource, service: CommonSurfServer, reason: String?) {
    source.sendTranslated("core.service.shutting-down", "server" to service.name)
    val stopped = SurfServerService.shutdown(service, reason?.let { miniMessage.deserialize(it) })
    source.sendTranslated(
        if (stopped) "core.service.shutdown-success" else "core.service.shutdown-failed",
        "server" to service.name,
    )
}

private suspend fun sudo(source: CommandSource, service: CommonSurfServer, command: String) {
    val sender = (source as? Player)?.username ?: "console"
    blockedSudoCommand(command)?.let { blocked ->
        sudoLog.atWarning().log("%s tried to run '%s' on %s (blocked: %s)", sender, command, service.name, blocked)
        source.sendTranslated("core.service.sudo-blocked", "server" to service.name)
        return
    }

    sudoLog.atInfo().log("%s runs '%s' as console on %s", sender, command, service.name)
    val ran = SurfServerService.executeCommand(service, command)
    source.sendTranslated(if (ran) "core.service.sudo-success" else "core.service.sudo-failed", "server" to service.name)
}
