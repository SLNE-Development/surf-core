@file:Suppress("RETURN_IN_FUNCTION_WITH_EXPRESSION_BODY_WARNING")

package dev.slne.surf.core.core.client.chat.message.format

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.uuidOrNull
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.service.DeletionService
import dev.slne.surf.core.core.client.chat.util.formatTime
import dev.slne.surf.core.core.client.chat.util.updateLinks
import dev.slne.surf.core.core.client.command.runServiceAction
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import java.time.Duration
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.TextDecoration

/** How long the buttons of a chat message work; they are kept by the server until then. */
private val BUTTON_LIFETIME: Duration = Duration.ofHours(1)

private fun buttonOptions(): ClickCallback.Options =
    ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(BUTTON_LIFETIME).build()

/**
 * The click action that deletes [messageData] everywhere. It checks
 * [CorePermissions.Chat.DELETE_MESSAGE] when clicked and deletes the message once; build it once
 * per message and share it among the viewers, see [GlobalMessageClicks].
 */
fun deleteClick(messageData: MessageData): ClickEvent<*> {
    val deleted = AtomicBoolean()

    return ClickEvent.callback({ clicked ->
        val uuid = clicked.uuidOrNull() ?: return@callback
        if (!ChatPlatform.hasPermission(uuid, CorePermissions.Chat.DELETE_MESSAGE)) return@callback
        if (deleted.get()) return@callback

        ChatPlatform.launchAsync {
            runServiceAction(clicked) {
                if (!deleted.compareAndSet(false, true)) return@runServiceAction

                val removed = try {
                    DeletionService.deleteMessage(messageData, deleter = clicked)
                } catch (e: Throwable) {
                    // Failed (e.g. Redis unreachable): the button must work again for everyone.
                    deleted.set(false)
                    throw e
                }

                if (!removed) {
                    clicked.sendTranslated("chat.message.delete-failed")
                }
            }
        }
    }, buttonOptions())
}

/**
 * The click action that teleports the clicking player to [target]; it checks
 * [CorePermissions.Chat.TELEPORT] when clicked. Build it once per message and share it among the
 * viewers, see [GlobalMessageClicks].
 */
fun teleportClick(target: UUID): ClickEvent<*> = ClickEvent.callback({ clicked ->
    val who = clicked.uuidOrNull() ?: return@callback
    if (!ChatPlatform.hasPermission(who, CorePermissions.Chat.TELEPORT)) return@callback

    ChatPlatform.teleportToPlayer(who, target)
}, buttonOptions())

/**
 * The click actions of one global chat message, created once per message and shared by the copies
 * of all viewers: one callback per message instead of one per message and viewer, each checking
 * the permission when clicked.
 */
class GlobalMessageClicks(messageData: MessageData) {
    val delete: ClickEvent<*> by lazy { deleteClick(messageData) }
    val teleportToSender: ClickEvent<*> by lazy { teleportClick(messageData.sender) }
}

/** The `[✘]` button that deletes the message ([click], see [deleteClick]); its hover is in [language]. */
fun SurfComponentBuilder.appendDelete(click: ClickEvent<*>, language: String) = append(buildText {
    darkSpacer("[")
    error("✘")
    darkSpacer("]")
    darkSpacer(" ")
    clickEvent(click)
    hoverEvent(SurfTranslations.translate(language, "chat.message.delete-hover"))
})

/**
 * The name of a chat message's sender: clicking it suggests `/msg <name> ` to everyone. Viewers
 * with [CorePermissions.Chat.TELEPORT] ([showTeleportButton]) additionally get a `[TP]` button in front
 * of the name that teleports them to the sender ([teleport], by default a new [teleportClick]). The
 * hovers are in [language], the viewer's.
 */
fun SurfComponentBuilder.appendName(
    name: String,
    senderUuid: UUID,
    prefix: String,
    showTeleportButton: Boolean,
    language: String,
    teleport: ClickEvent<*>? = null,
) = append {
    if (showTeleportButton) {
        appendTeleport(name, senderUuid, language, teleport ?: teleportClick(senderUuid))
    }

    append(nameComponent(name, prefix, language))
}

/** The prefixed [name], suggesting `/msg <name> ` when clicked; its hover is in [language]. */
fun nameComponent(name: String, prefix: String, language: String): Component = buildText {
    append(miniMessage.deserialize(prefix + name))
    clickSuggestsCommand("/msg $name ")
    hoverEvent(SurfTranslations.translate(language, "chat.message.name-hover", "player" to name))
}

fun buildConnectionMessage(name: String, prefix: String, joined: Boolean): Component = buildText {
    darkSpacer("[")
    if (joined) {
        success("+")
    } else {
        error("-")
    }
    darkSpacer("] ")
    append(miniMessage.deserialize(prefix + name))
}

/**
 * The `[TP]` button that teleports the clicking player to the player [uuid] (called [name]) with
 * [click] (by default a new [teleportClick]); its hover is in [language].
 */
fun SurfComponentBuilder.appendTeleport(
    name: String,
    uuid: UUID,
    language: String,
    click: ClickEvent<*> = teleportClick(uuid),
) = append {
    darkSpacer("[")
    info("TP")
    darkSpacer("]")
    darkSpacer(" ")
    clickEvent(click)
    hoverEvent(SurfTranslations.translate(language, "chat.message.teleport-hover", "player" to name))
}

fun SurfComponentBuilder.appendSpyIcon() = append {
    spacer("[")
    info("SPY")
    spacer("]")
}

fun SurfComponentBuilder.appendBotIcon() = append {
    darkSpacer(">>")
    appendSpace()
    error("AUTOMOD", TextDecoration.BOLD)
    appendSpace()
    spacer("|")
    appendSpace()
}

fun SurfComponentBuilder.appendStatusIcon(status: Boolean) = append {
    darkSpacer("[")
    if (status) {
        text("✔", Colors.GREEN)
    } else {
        text("✘", Colors.RED)
    }
    darkSpacer("]")
    appendSpace()
}

fun SurfComponentBuilder.appendLinePrefix() = darkSpacer(">")

/** Who wrote [messageData] ([senderName]), when and on which server, in [language]. */
fun messageDetails(senderName: String, messageData: MessageData, language: String): Component =
    SurfTranslations.translate(
        language,
        "chat.message.details",
        "player" to senderName,
        "time" to messageData.sentAt.formatTime(),
        "server" to messageData.server,
    )

/** A private message as its receiver sees it, in [language]. */
suspend fun formatIncomingPm(messageData: MessageData, language: String) = buildText {
    val senderUser = messageData.senderUser()
    val senderName = senderUser.lastKnownNameOrUuid()

    darkSpacer(">> ")
    text("PM", Colors.RED)
    darkSpacer(" | ")
    variableValue(senderName)
    darkSpacer(" -> ")
    variableValue(SurfTranslations.translator.raw("chat.msg.you-receiver", language))
    darkSpacer(" >> ")
    append(updateLinks(messageData.message, language))
    hoverEvent(messageDetails(senderName, messageData, language))
    clickSuggestsCommand("/msg $senderName ")
}

/** A private message as its sender sees it, in [language]. */
suspend fun formatOutgoingPm(messageData: MessageData, language: String) = buildText {
    val receiverName = messageData.receiverUser()?.lastKnownName() ?: "Error"

    darkSpacer(">> ")
    text("PM", Colors.RED)
    darkSpacer(" | ")
    variableValue(SurfTranslations.translator.raw("chat.msg.you-sender", language))
    darkSpacer(" -> ")
    variableValue(receiverName)
    darkSpacer(" >> ")
    append(updateLinks(messageData.message, language))

    hoverEvent(messageDetails(receiverName, messageData, language))
    clickSuggestsCommand("/msg $receiverName ")
}

/** The team chat message [messageData] of [senderName] (LuckPerms prefix [senderPrefix]) in [language]. */
fun formatTeamchat(messageData: MessageData, senderName: String, senderPrefix: String, language: String) = buildText {
    darkSpacer(">> ")
    text("TEAM", Colors.RED, TextDecoration.BOLD)
    darkSpacer(" | ")
    appendName(senderName, messageData.sender, senderPrefix, showTeleportButton = false, language)
    darkSpacer(" >> ")
    append(updateLinks(messageData.message, language))

    hoverEvent(messageDetails(senderName, messageData, language))
    clickSuggestsCommand("/teamchat ")
}

/**
 * Formats the direct message in [messageData] for the spy [spy], who is on this server, in the
 * spy's language; the teleport button is only shown when [spy] may teleport and the receiver is on
 * this server too.
 */
suspend fun formatPmSpy(messageData: MessageData, spy: UUID) = buildText {
    val receiver = messageData.receiver ?: return Component.empty()
    val receiverUser = messageData.receiverUser()
    val receiverName = receiverUser?.lastKnownName() ?: return Component.empty()
    val senderName = messageData.senderUser().lastKnownName() ?: return Component.empty()
    val language = SurfTranslations.language(spy)

    appendSpyIcon()
    appendSpace()

    if (ChatPlatform.hasPermission(spy, CorePermissions.Chat.TELEPORT) && ChatPlatform.isOnline(receiver)) {
        appendTeleport(receiverName, receiver, language)
    }

    variableValue(senderName)
    appendSpace()
    darkSpacer("-->")
    appendSpace()
    variableValue(receiverName)
    spacer(":")
    appendSpace()
    append(updateLinks(messageData.message, language))
    hoverEvent(messageDetails(senderName, messageData, language))
    clickSuggestsCommand("/msg $senderName ")
}

/**
 * Tells the team in [language] that the message [data] of [senderName] was deleted, by
 * [deleterName] or (when `null`) automatically.
 */
fun messageDeletedNotification(data: MessageData, senderName: String, deleterName: String?, language: String): Component =
    if (deleterName != null) {
        SurfTranslations.translate(
            language, "chat.message.deleted-notify-by",
            "deleter" to deleterName, "player" to senderName, "message" to data.message,
        )
    } else {
        SurfTranslations.translate(
            language, "chat.message.deleted-notify",
            "player" to senderName, "message" to data.message,
        )
    }
