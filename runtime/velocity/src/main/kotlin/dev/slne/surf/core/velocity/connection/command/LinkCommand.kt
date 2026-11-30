package dev.slne.surf.core.velocity.connection.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.connection.SurfConnectionApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.velocity.command.argument.offlinePlayerArgument
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.command.anyExecutorSuspend
import dev.slne.surf.core.velocity.command.failCommand
import dev.slne.surf.core.velocity.command.playerExecutorSuspend
import dev.slne.surf.core.velocity.connection.ConnectionVelocityFeature
import dev.slne.surf.core.velocity.connection.config
import dev.slne.surf.core.velocity.connection.config.CONNECTION_FEATURE
import dev.slne.surf.core.velocity.connection.config.ConnectionSecrets
import dev.slne.surf.core.velocity.connection.httpClient
import io.ktor.client.request.*
import io.ktor.http.*
import java.util.*
import kotlin.system.measureTimeMillis
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.format.TextDecoration


/**
 * `/link` explains where accounts are linked, `/link <code>` confirms a link.
 */
fun linkCommand() = commandTree("link") {
    withPermission(CorePermissions.Connection.COMMAND_LINK)

    playerExecutor { player, _ ->
        val accountLinkingPage = config.accountLinkingPage
        player.sendText {
            appendInfoPrefix()
            info("Du kannst deine Konten unter ")
            append {
                variableValue(accountLinkingPage)
                decorate(TextDecoration.UNDERLINED)
                clickOpensUrl(accountLinkingPage)
            }

            info(" verknüpfen.")
        }
    }

    stringArgument("code") {
        playerExecutorSuspend { player, arguments ->
            val code: String by arguments

            if (!respondMinecraftAuth(player.uniqueId, code)) {
                failCommand("Es ist ein Fehler aufgetreten. Bitte versuche es später erneut.")
            }

            player.sendText {
                appendSuccessPrefix()
                success("Dein Minecraft Account wurde erfolgreich verifiziert.")
            }
        }
    }
}

/**
 * The actions of `/surfcorevelocity connection`.
 */
fun connectionAdminActions() = listOf(
    VelocityAdminAction("reload", CorePermissions.Connection.ADMIN_RELOAD, "Lädt die Connection-Konfiguration neu") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { ConnectionVelocityFeature.socialConfigManager.reload() }
            sender.sendMessage(CommandMessages.configReloaded(CONNECTION_FEATURE, millis))
        }
    },

    VelocityAdminAction(
        "lookup",
        CorePermissions.Connection.ADMIN_LOOKUP,
        "Zeigt die verknüpften Twitch- und Discord-Konten eines Spielers",
        "<spieler>"
    ) {
        offlinePlayerArgument("spieler")
        anyExecutorSuspend { sender, arguments ->
            val target = arguments.awaitingOrNull<SurfPlayer?>("spieler") ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)
            val name = target.lastKnownNameOrUuid()

            val start = System.currentTimeMillis()
            val linkedAccounts = linkedAccountNames(target.uuid)

            sender.sendMessage(buildText {
                appendInfoPrefix()
                variableValue(name)

                if (linkedAccounts.isEmpty()) {
                    info(" hat keine verknüpften Konten.")
                } else {
                    info(" ist mit dem ")
                    linkedAccounts.forEachIndexed { index, account ->
                        if (index > 0) info(" und dem ")
                        variableValue(account)
                    }
                    info(" verknüpft.")
                }

                spacer(" (${System.currentTimeMillis() - start}ms)")
            })
        }
    },
)

/**
 * The display names of the Twitch and Discord accounts linked to [playerUuid], Twitch first.
 */
private suspend fun linkedAccountNames(playerUuid: UUID): List<String> = coroutineScope {
    val discord = async { SurfConnectionApi.findDiscordConnection(playerUuid) }
    val twitch = async { SurfConnectionApi.findTwitchConnection(playerUuid) }

    listOfNotNull(
        twitch.await()?.let { "Twitch-Konto '${it.twitchName}'" },
        discord.await()?.let { "Discord-Konto '${it.discordName}'" }
    )
}

private suspend fun respondMinecraftAuth(playerUuid: UUID, code: String): Boolean =
    withTimeoutOrNull(5.seconds) {
        runCatching {
            httpClient.post {
                url(config.minecraftLinkEndpoint)
                contentType(ContentType.Application.Json)
                bearerAuth(ConnectionSecrets.minecraftAuthToken)
                userAgent("surf-core-velocity/LinkCommand")

                setBody(MinecraftLinkRequest(playerUuid.toString(), code))
            }.status.isSuccess()
        }.getOrDefault(false)
    } ?: false

@Serializable
private data class MinecraftLinkRequest(
    val minecraftUuid: String,
    val code: String
)
