package dev.slne.surf.core.paper.discordlink

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.asLoadingCache
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.connection.rpc.connectionRpcService
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.join.language
import dev.slne.surf.core.core.common.discordlink.DiscordMemberShipRequest
import dev.slne.surf.core.core.common.discordlink.DiscordMemberShipResponse
import dev.slne.surf.core.core.common.permission.CorePermissions
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import net.kyori.adventure.text.Component

/**
 * The `discord-link` join gate (formerly surf-whitelist): the player needs a Discord account linked
 * on the website and, if [DiscordLinkConfig.membershipRequired], membership on our Discord server.
 */
object DiscordLinkRequirement : JoinRequirement {
    const val ID = "discord-link"

    private val log = logger()

    /** The bot's answers, as before for five minutes (joining Discord takes effect after that). */
    private val membershipCache = Caffeine.newBuilder()
        .expireAfterWrite(5.minutes)
        .asLoadingCache<Long, Boolean> { discordId ->
            SurfCoreClient.redisApi.sendRequest<DiscordMemberShipResponse>(
                DiscordMemberShipRequest(discordId),
                5.seconds.inWholeMilliseconds,
            ).isMember
        }

    override suspend fun check(attempt: JoinAttempt): Component? {
        val config = discordLinkConfig
        if (!config.enabled || attempt.hasPermission(CorePermissions.DiscordLink.BYPASS)) {
            return null
        }

        val discordId = connectionRpcService.findDiscordAccountId(attempt.uuid)
            ?: return kickMessage(attempt.language(), "not-linked")

        if (config.membershipRequired && !isDiscordMember(discordId)) {
            // checked last: it is the only check that leaves the network (the bot)
            return kickMessage(attempt.language(), "not-member")
        }

        return null
    }

    /** `false` when the bot cannot be asked, as before: the gate stays closed. */
    private suspend fun isDiscordMember(discordId: Long) = runCatching {
        membershipCache.get(discordId)
    }.onFailure {
        log.atWarning().log("Failed to request the Discord membership of %s: %s", discordId, it.message)
    }.getOrDefault(false)

    /** The former plugin's own layout (not surf-api's disconnect layout), texts in [language]. */
    private fun kickMessage(language: String, kind: String) = buildText {
        appendNewline(2)
        primary("CASTCRAFTER")
        appendNewline()
        primary("COMMUNITY SERVER")
        appendNewline(2)
        append(SurfTranslations.translate(language, "discord-link.kick.$kind-title"))
        appendNewline(3)
        append(SurfTranslations.translate(language, "discord-link.kick.$kind"))
        appendNewline()
        append(SurfTranslations.translate(language, "discord-link.kick.support"))
        appendNewline(2)
        primary("discord.gg/castcrafter")
    }
}
