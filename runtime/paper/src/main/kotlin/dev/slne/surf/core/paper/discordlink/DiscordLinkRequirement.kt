package dev.slne.surf.core.paper.discordlink

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.asLoadingCache
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.client.connection.rpc.connectionRpcService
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
            SurfPlayerClient.redisApi.sendRequest<DiscordMemberShipResponse>(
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
            ?: return notLinked

        if (config.membershipRequired && !isDiscordMember(discordId)) {
            // checked last: it is the only check that leaves the network (the bot)
            return notMember
        }

        return null
    }

    /** `false` when the bot cannot be asked, as before: the gate stays closed. */
    private suspend fun isDiscordMember(discordId: Long) = runCatching {
        membershipCache.get(discordId)
    }.onFailure {
        log.atWarning().log("Failed to request the Discord membership of %s: %s", discordId, it.message)
    }.getOrDefault(false)

    private val notLinked = kickMessage(
        "DU HAST DEINEN DISCORD ACCOUNT NICHT VERKNÜPFT",
        "Um auf diesem Server spielen zu können, musst du deinen Discord Account mit Minecraft " +
            "verlinken. Weitere Informationen findest du unter https://auth.castcrafter.de/account?tabs=accounts"
    )

    private val notMember = kickMessage(
        "DU BEFINDEST DICH NICHT AUF UNSEREM DISCORD SERVER",
        "Um auf diesem Server spielen zu können, musst du unserem Discord Server beitreten. " +
            "https://discord.gg/castcrafter"
    )

    private fun kickMessage(header: String, reason: String) = buildText {
        appendNewline(2)
        primary("CASTCRAFTER")
        appendNewline()
        primary("COMMUNITY SERVER")
        appendNewline(2)
        error(header)
        appendNewline(3)
        spacer(reason)
        appendNewline()
        spacer("Sollte dies ein Fehler sein, kontaktiere bitte den Support.")
        appendNewline(2)
        primary("discord.gg/castcrafter")
    }
}
