package dev.slne.surf.core.core.client.chat.processor.post

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.core.client.SurfCoreClient.redisApi
import dev.slne.surf.core.core.client.chat.ai.OpenAiService
import dev.slne.surf.core.core.client.chat.config.aiModerationConfig
import dev.slne.surf.core.core.client.chat.message.format.appendBotIcon
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.redis.event.AiModerationNoticeRedisEvent
import dev.slne.surf.core.core.client.chat.rpc.chatModerationRpcService
import dev.slne.surf.core.core.client.chat.service.DeletionService
import dev.slne.surf.core.core.client.chat.util.hasPermission
import dev.slne.surf.core.core.client.chat.webhook.DiscordClient
import dev.slne.surf.core.core.client.chat.webhook.DiscordMessages
import dev.slne.surf.core.core.client.command.runServiceAction
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.util.OptionalDependencies
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationAction
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationResult
import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.punish.api.common.punishment.PunishType
import dev.slne.surf.punish.api.common.user.PunishmentUser
import java.net.URI
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.text.event.ClickEvent

object AiModerationPostChatProcessor : PostChatProcessor {
    private val log = logger()

    override suspend fun process(messageContext: MessageContext) {
        if (messageContext.isCancelled) {
            return
        }

        if (!aiModerationConfig.isActive) {
            return
        }

        processMessage(messageContext.messageData)
    }

    /** The client of the moderation webhook, shared by all requests; rebuilt when the URL changes. */
    @Volatile
    private var webhook: Pair<String, DiscordClient>? = null

    private fun webhookClient(url: String): DiscordClient = synchronized(this) {
        webhook?.let { (builtFor, client) -> if (builtFor == url) return client }

        val client = DiscordClient(URI.create(url).toURL())
        webhook?.second?.close()
        webhook = url to client
        client
    }

    private suspend fun postWebhook(
        messageData: MessageData,
        classification: ModerationClassificationResult,
        deleted: Boolean,
    ) {
        val url = aiModerationConfig.webhookUrl.trim()
        if (url.isEmpty()) return

        try {
            val senderName = nameOrUuid(messageData.sender)
            val receiverName = messageData.receiver?.let { nameOrUuid(it) }

            val jsonPayload = DiscordMessages.moderationModerated(
                messageData,
                classification,
                senderName,
                receiverName,
                deleted,
            )

            if (!webhookClient(url).sendJson(jsonPayload)) {
                log.atWarning().log("Discord API rejected the AI moderation webhook request.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("Failed to send webhook for AI moderation")
        }
    }

    private suspend fun nameOrUuid(uuid: UUID): String {
        return SurfPlayer(uuid).lastKnownNameOrUuid()
    }

    suspend fun processMessage(messageData: MessageData) {
        val config = aiModerationConfig
        if (!config.isActive || !config.moderates(messageData.type)) {
            return
        }

        if (messageData.sender.hasPermission(CorePermissions.Chat.BYPASS_FILTER)) {
            return
        }

        val plain = messageData.plainMessage
        val classification = try {
            OpenAiService.classifyChatMessage(plain, messageData.type.value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("Failed to classify message %s", messageData.messageUuid)
            return
        } ?: return // OpenAI is considered unavailable for now

        if (classification.action == ModerationClassificationAction.NONE) {
            return
        }

        FeatureMetrics.chatModerated()

        // Delete and mute first: the message must not stay visible while Discord and Redis answer.
        val deleted = when (classification.action) {
            ModerationClassificationAction.DELETE -> deleteMessage(messageData, classification.action)

            ModerationClassificationAction.MUTE -> deleteMessage(messageData, classification.action).also {
                if (aiModerationConfig.autoMuteEnabled) {
                    if (OptionalDependencies.surfPunish) {
                        isolated("mute ${messageData.sender}") { mutePlayer(messageData, classification) }
                    } else {
                        log.atWarning().log(
                            "AI moderation wants to mute %s, but surf-punish is not installed on this server",
                            messageData.sender
                        )
                    }
                }
            }

            else -> false
        }

        coroutineScope {
            // Every server renders the notice itself, see AiModerationNoticeRedisEvent.
            launch {
                isolated("publish the moderation notice") {
                    redisApi.publishEvent(AiModerationNoticeRedisEvent(messageData, classification.action)).await()
                }
            }
            launch { postWebhook(messageData, classification, deleted) }
            launch {
                isolated("log the AI moderation") {
                    chatModerationRpcService.createModerationLog(messageData, classification)
                }
            }
        }
    }

    /** Runs [block], logging instead of throwing when it fails, so the other steps still run. */
    private suspend inline fun isolated(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("AI moderation: failed to %s", what)
        }
    }

    /**
     * Shows the moderation notice for [messageData], flagged with [action], to the team members on
     * this server, each in their language. The delete button of a
     * [ModerationClassificationAction.SILENT_FLAG] deletes the message on every server.
     */
    suspend fun showModerationNotice(messageData: MessageData, action: ModerationClassificationAction) {
        val plain = messageData.plainMessage
        val name = messageData.senderUser().lastKnownNameOrUuid()

        val preview = buildText {
            text(plain.take(20), Colors.WHITE)
            if (plain.length > 20) {
                text("...", Colors.GRAY)
            }

            hoverEvent(buildText {
                text(plain, Colors.WHITE)
            })
        }

        ChatPlatform.broadcast(CorePermissions.Chat.TEAM_NOTIFY_MODERATION) { language ->
            buildText {
                appendBotIcon()
                append(
                    SurfTranslations.translate(
                        language, "chat.moderation.notice",
                        "player" to name, "type" to messageData.type.value, "message" to preview,
                    )
                )

                if (action == ModerationClassificationAction.SILENT_FLAG) {
                    append(deleteButton(messageData, action, language))
                }
            }
        }
    }

    /** The `[LÖSCHEN]` button of a notice in [language] that deletes [messageData] everywhere. */
    private fun deleteButton(messageData: MessageData, action: ModerationClassificationAction, language: String) =
        buildText {
            spacer(" [")
            text(SurfTranslations.translator.raw("chat.moderation.delete-label", language), Colors.RED)
            spacer("]")
            hoverEvent(buildText {
                text(SurfTranslations.translator.raw("chat.moderation.delete-hover", language), Colors.RED)
            })
            clickEvent(ClickEvent.callback { clicked ->
                ChatPlatform.launchAsync {
                    runServiceAction(clicked) {
                        val deleted = DeletionService.deleteMessage(
                            messageData,
                            deleter = clicked,
                            deletionReason = "AI classification: ${action.name}",
                            notifyTeam = false
                        )

                        if (!deleted) {
                            clicked.sendTranslated("chat.moderation.delete-failed")
                        }
                    }
                }
            })
        }

    /** Deletes [messageData] everywhere; whether it could be removed from the chat. */
    private suspend fun deleteMessage(
        messageData: MessageData,
        action: ModerationClassificationAction
    ): Boolean {
        var deleted = false
        isolated("delete message ${messageData.messageUuid}") {
            deleted = DeletionService.deleteMessage(
                messageData,
                deletionReason = "AI classification: ${action.name}",
            )
        }

        if (!deleted) {
            log.atWarning().log("AI moderation could not remove message %s from the chat", messageData.messageUuid)
        }

        return deleted
    }

    private suspend fun mutePlayer(
        messageData: MessageData,
        classification: ModerationClassificationResult
    ) {
        PunishmentUser.byUuid(messageData.sender)
            .punish(PunishType.MUTE.Expirable(OffsetDateTime.now().plusDays(aiModerationConfig.autoMuteDurationDays)) {
                note(buildString {
                    append("[AI MODERATION] Schwerwiegendes Chatverhalten: [")
                    val scores = classification.flaggedScores.entries
                        .sortedByDescending { it.value }

                    for (entry in scores) {
                        val scorePercent = entry.value * 100
                        append("${entry.key.name}=${"%.2f".format(scorePercent)} %")
                        if (entry != scores.last()) {
                            append(", ")
                        }
                    }

                    append("]")
                })
            }, "Schwerwiegendes unangemessenes Chatverhalten")
    }
}
