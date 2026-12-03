package dev.slne.surf.core.velocity.connection.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.connection.SurfConnectionApi
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.api.core.messages.joinToComponent
import net.kyori.adventure.text.Component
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
import dev.slne.surf.api.core.util.logger
import kotlin.coroutines.cancellation.CancellationException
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
        player.sendTranslated("connection.link.info", "page" to buildText {
            variableValue(accountLinkingPage)
            decorate(TextDecoration.UNDERLINED)
            clickOpensUrl(accountLinkingPage)
        })
    }

    stringArgument("code") {
        playerExecutorSuspend { player, arguments ->
            val code: String by arguments

            if (!linkAttempts.tryAcquire(player.uniqueId)) {
                failCommand(player.translate("connection.link.rate-limited"))
            }

            when (respondMinecraftAuth(player.uniqueId, player.username, code)) {
                LinkResult.VERIFIED -> player.sendTranslated("connection.link.verified")
                LinkResult.REJECTED -> failCommand(player.translate("connection.link.invalid-code"))
                LinkResult.UNAVAILABLE -> failCommand(player.translate("connection.link.failed"))
            }
        }
    }
}

/**
 * The actions of `/surfcorevelocity connection`.
 */
fun connectionAdminActions() = listOf(
    VelocityAdminAction("reload", CorePermissions.Connection.ADMIN_RELOAD, "connection.admin.help.reload") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { ConnectionVelocityFeature.socialConfigManager.reload() }
            sender.sendMessage(CommandMessages.configReloaded(CONNECTION_FEATURE, millis, sender.language()))
        }
    },

    VelocityAdminAction(
        "lookup",
        CorePermissions.Connection.ADMIN_LOOKUP,
        "connection.admin.help.lookup",
        "<player>"
    ) {
        offlinePlayerArgument("player")
        anyExecutorSuspend { sender, arguments ->
            val target = arguments.awaitingOrNull<SurfPlayer?>("player")
                ?: failCommand(sender.translate("common.command.player-not-found"))
            val name = target.lastKnownNameOrUuid()
            val language = sender.language()

            val start = System.currentTimeMillis()
            val linkedAccounts = linkedAccounts(target.uuid, language)
            val millis = (System.currentTimeMillis() - start).toString()

            if (linkedAccounts.isEmpty()) {
                sender.sendTranslated("connection.lookup.none", "player" to name, "millis" to millis)
            } else {
                sender.sendTranslated(
                    "connection.lookup.linked",
                    "player" to name,
                    "accounts" to linkedAccounts.joinToComponent { it },
                    "millis" to millis,
                )
            }
        }
    },
)

/**
 * The Twitch and Discord accounts linked to [playerUuid] as shown in [language], Twitch first.
 */
private suspend fun linkedAccounts(playerUuid: UUID, language: String): List<Component> = coroutineScope {
    val discord = async { SurfConnectionApi.findDiscordConnection(playerUuid) }
    val twitch = async { SurfConnectionApi.findTwitchConnection(playerUuid) }

    listOfNotNull(
        twitch.await()?.let { SurfTranslations.translate(language, "connection.lookup.twitch", "name" to it.twitchName) },
        discord.await()?.let { SurfTranslations.translate(language, "connection.lookup.discord", "name" to it.discordName) },
    )
}

private val log = logger()

/** Attempts per player on this proxy; reset after a minute. */
private val linkAttempts = LinkAttempts()

private enum class LinkResult {
    VERIFIED,

    /** The auth service refused the code (4xx): wrong or expired. */
    REJECTED,

    /** The auth service could not be asked or failed (timeout, 5xx, 401/403 = our token). */
    UNAVAILABLE,
}

/**
 * Confirms [code] for [playerUuid] at the auth service. Failures are logged with status or cause,
 * never with the code or the token.
 */
private suspend fun respondMinecraftAuth(playerUuid: UUID, playerName: String, code: String): LinkResult {
    val status = try {
        withTimeoutOrNull(5.seconds) {
            httpClient.post {
                url(config.minecraftLinkEndpoint)
                contentType(ContentType.Application.Json)
                bearerAuth(ConnectionSecrets.minecraftAuthToken)
                userAgent("surf-core-velocity/LinkCommand")

                setBody(MinecraftLinkRequest(playerUuid.toString(), code))
            }.status
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.atWarning().withCause(e).log("Link request of %s could not be sent", playerName)
        return LinkResult.UNAVAILABLE
    }

    return when {
        status == null -> {
            log.atWarning().log("Link request of %s timed out", playerName)
            LinkResult.UNAVAILABLE
        }

        status.isSuccess() -> LinkResult.VERIFIED
        status == HttpStatusCode.Unauthorized || status == HttpStatusCode.Forbidden -> {
            log.atSevere().log("The auth service refused our token (%s); check the minecraft auth token", status)
            LinkResult.UNAVAILABLE
        }

        status.value in 400..499 -> {
            log.atInfo().log("Link code of %s refused (%s)", playerName, status)
            LinkResult.REJECTED
        }

        else -> {
            log.atWarning().log("Link request of %s failed (%s)", playerName, status)
            LinkResult.UNAVAILABLE
        }
    }
}

@Serializable
private data class MinecraftLinkRequest(
    val minecraftUuid: String,
    val code: String
)
