package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.clan.ClanCreationResult
import dev.slne.surf.core.api.clan.clan.ClanTagColorUpdate
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.invite.ClanInviteAcceptResult
import dev.slne.surf.core.api.clan.invite.ClanInviteResult
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.permission.ClanPermission
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.core.client.clan.ClanClient
import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.clan.notify.ClanNotifications
import dev.slne.surf.core.core.client.clan.redis.ClanCaches
import dev.slne.surf.core.core.client.clan.services.ClientClanService
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.i18n.unknownPageMessage
import dev.slne.surf.core.core.client.util.usernameOrUuid
import java.util.*
import kotlin.system.measureTimeMillis
import net.kyori.adventure.text.event.ClickEvent

/**
 * The clan commands every platform runs: the platforms only parse the arguments, provide click
 * callbacks for confirmations and hand the outcome back to the sender. Every answer is rendered in
 * the sender's `language`; messages to other players are rendered in theirs
 * ([ClanNotifications]).
 */
object ClanCommands {

    private suspend fun clanOf(player: UUID): Clan? = SurfClanApi.findClanByPlayer(player)

    private fun fail(language: String, key: String, vararg placeholders: Pair<String, Any?>) =
        failure(SurfTranslations.translate(language, key, *placeholders))

    private fun answer(language: String, key: String, vararg placeholders: Pair<String, Any?>) =
        reply(SurfTranslations.translate(language, key, *placeholders))

    suspend fun create(player: UUID, name: String, tag: String, language: String): CommandOutcome {
        val result = SurfClanApi.createClan(player, name, tag)
        if (result !is ClanCreationResult.Success) {
            return failure(clanCreationFailedMessage(result, language))
        }

        return reply(clanCreatedMessage(result.clan, language))
    }

    /** Shows [clan], or the clan of [player] when no clan is given. */
    suspend fun info(player: UUID?, clan: Clan?, language: String): CommandOutcome {
        val shown = clan ?: player?.let { clanOf(it) } ?: return fail(language, "clan.common.not-in-clan")
        return reply(ClanComponents.renderClanInformation(shown, language))
    }

    suspend fun whois(targetUuid: UUID, targetName: String, language: String): CommandOutcome =
        reply(whoisMessage(language, targetName, clanOf(targetUuid)))

    /** Lists the members of [clan], or of the clan of [viewer] when no clan is given. */
    suspend fun members(viewer: PlayerViewer, clan: Clan?, language: String): CommandOutcome {
        val shown = clan ?: viewer.uuid?.let { clanOf(it) } ?: return fail(language, "clan.common.not-in-clan")
        val data = collectClanMemberData(shown, viewer)

        return reply(clanMembersPagination(shown, language).renderComponent(data))
    }

    suspend fun list(page: Int, language: String): CommandOutcome {
        val clans = ClientClanService.fetchAllClansWithoutMembersSortByMemberCount()
        unknownPageMessage(language, page, clans.size)?.let { return failure(it) }

        val pagination = translatedPagination<Clan>(language) {
            title { append(SurfTranslations.translate(language, "clan.list.title")) }

            rowRenderer { clan, _ ->
                listOf(
                    SurfTranslations.translate(language, "clan.list.entry", "name" to clan.name, "tag" to clan.tag)
                        .hoverEvent(SurfTranslations.translate(language, "clan.common.info-hover"))
                        .clickEvent(ClickEvent.runCommand("/clan info ${clan.tag}"))
                )
            }
        }

        return reply(pagination.renderComponent(clans, page))
    }

    // region invitations

    suspend fun invite(
        player: UUID,
        playerName: String,
        invitee: UUID,
        inviteeName: String,
        language: String,
    ): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")

        if (!clan.hasMemberPermission(player, ClanPermission.INVITE)) return fail(language, "clan.invite.no-permission")
        if (invitee == player) return fail(language, "common.command.not-yourself")

        return when (clan.invite(invitee, player)) {
            ClanInviteResult.AlreadyInClan -> fail(language, "clan.invite.invitee-in-clan")
            ClanInviteResult.AlreadyInvited -> fail(language, "clan.invite.invitee-already-invited")
            ClanInviteResult.InvitationsDisabled -> fail(language, "clan.invite.invitee-disabled")
            is ClanInviteResult.Success -> {
                ClanNotifications.send(
                    listOf(invitee), "clan.invite.received",
                    texts = mapOf("player" to playerName, "clan" to clan.name),
                    inviteTag = clan.tag,
                )

                reply(inviteSentMessage(inviteeName, clan, language))
            }
        }
    }

    suspend fun revoke(player: UUID, invite: ClanInvite, language: String): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")
        if (!clan.hasMemberPermission(player, ClanPermission.INVITE)) return fail(language, "clan.invite.no-permission")

        if (!invite.revoke()) return fail(language, "clan.invite.revoke-failed")

        return answer(language, "clan.invite.revoked", "player" to usernameOrUuid(invite.invited))
    }

    /**
     * The failure `/clan accept` answers before it even looks for the invitation, if [player]
     * already is in a clan (so the answer does not depend on whether an invitation exists); `null`
     * otherwise. Used by the invitation argument on Paper and the executor on Minestom.
     */
    suspend fun alreadyInClan(player: UUID, language: String): CommandOutcome.Failure? =
        if (clanOf(player) == null) null
        else CommandOutcome.Failure(SurfTranslations.translate(language, "clan.common.already-in-clan"))

    suspend fun accept(playerName: String, invite: ClanInvite, language: String): CommandOutcome =
        when (val result = invite.accept()) {
            ClanInviteAcceptResult.AlreadyInClan -> fail(language, "clan.common.already-in-clan")
            ClanInviteAcceptResult.InviteNotFound -> fail(language, "clan.invite.not-found")
            is ClanInviteAcceptResult.Accepted -> {
                val clan = result.clan
                ClanNotifications.broadcast(clan, "clan.invite.member-joined", texts = mapOf("player" to playerName))
                reply(inviteAcceptedMessage(clan, language))
            }
        }

    suspend fun deny(playerName: String, invite: ClanInvite, language: String): CommandOutcome {
        if (!invite.revoke()) return fail(language, "clan.invite.already-denied")

        ClanNotifications.send(
            listOf(invite.invitedBy), "clan.invite.denied-notification", texts = mapOf("player" to playerName)
        )

        return answer(language, "clan.invite.denied")
    }

    // endregion

    // region members

    suspend fun kick(player: UUID, playerName: String, member: ClanMember, language: String): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")

        if (player == member.uuid) return fail(language, "clan.kick.self")
        if (!clan.isMember(member.uuid)) return fail(language, "clan.common.not-in-your-clan")
        if (!clan.hasMemberPermission(player, ClanPermission.KICK)) return fail(language, "clan.kick.no-permission")

        val executor = clan.getMember(player) ?: return fail(language, "clan.common.not-in-clan")
        if (member.role >= executor.role) return fail(language, "clan.kick.same-or-higher-role")

        val memberName = usernameOrUuid(member.uuid)
        if (!clan.removeMember(member)) return fail(language, "clan.kick.failed")

        // The remaining members and the kicked player, who is no longer in clan.members.
        ClanNotifications.send(
            clan.members.map { it.uuid } + member.uuid,
            "clan.kick.announcement",
            texts = mapOf("member" to memberName, "actor" to playerName),
        )
        return CommandOutcome.Silent
    }

    /** Promotes or demotes [member] by one role on behalf of [player] and announces it to the clan. */
    suspend fun changeRole(
        player: UUID,
        playerName: String,
        member: ClanMember,
        change: RoleChange,
        language: String,
    ): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")

        if (!clan.isMember(member.uuid)) return fail(language, "clan.common.not-in-your-clan")
        if (member.uuid == player) return fail(language, "${change.area}.self")

        val permission = change.pick(ClanPermission.PROMOTE, ClanPermission.DEMOTE)
        if (!clan.hasMemberPermission(player, permission)) return fail(language, "${change.area}.no-permission")

        val executor = clan.getMember(player) ?: return fail(language, "clan.common.not-in-clan")
        if (member.role >= executor.role) return fail(language, "${change.area}.same-or-higher-role")

        val oldRole = member.role
        if (!change.pick(oldRole.hasNextRole(), oldRole.hasPreviousRole())) {
            return fail(language, change.pick("clan.promote.highest-role", "clan.demote.lowest-role"))
        }

        val newRole = change.pick(oldRole.nextRole(), oldRole.previousRole())
        if (!member.changeRole(newRole)) return fail(language, "clan.role.change-failed")

        ClanNotifications.broadcast(
            clan, "${change.area}.announcement",
            texts = mapOf("member" to usernameOrUuid(member.uuid), "actor" to playerName),
            roles = mapOf("old" to oldRole, "new" to newRole),
        )
        return CommandOutcome.Silent
    }

    private fun <T> RoleChange.pick(promoted: T, demoted: T): T = when (this) {
        RoleChange.PROMOTED -> promoted
        RoleChange.DEMOTED -> demoted
    }

    /**
     * Asks [player] to confirm leaving their clan; [click] creates the confirming click event for
     * the clan's uuid.
     */
    suspend fun leave(player: UUID, language: String, click: (clanUuid: UUID) -> ClickEvent<*>): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")
        if (clan.isOwnedBy(player)) return fail(language, "clan.leave.owner")

        return reply(leaveConfirmationMessage(clan, language, click(clan.uuid)))
    }

    /**
     * Asks [player] to confirm deleting their clan; [click] creates the confirming click event for
     * the clan's uuid.
     */
    suspend fun delete(player: UUID, language: String, click: (clanUuid: UUID) -> ClickEvent<*>): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")
        clan.canBeDisbandedBy(player)?.let { return failure(it.message(language)) }

        return reply(disbandConfirmationMessage(clan, language, click(clan.uuid)))
    }

    // endregion

    // region options

    suspend fun discord(player: UUID, rawLink: String, language: String): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")
        if (!clan.hasMemberPermission(player, ClanPermission.DISCORD)) return fail(language, "clan.discord.no-permission")

        val link = rawLink.trim()

        if (isRemoveDiscordLink(link)) {
            clan.setDiscordInvite(null)
            return answer(language, "clan.discord.removed")
        }

        if (clan.activeMemberCount < Clan.DISCORD_LINK_REQUIRED_MEMBERS) {
            return fail(language, "clan.discord.not-enough-members", "count" to Clan.DISCORD_LINK_REQUIRED_MEMBERS.toString())
        }
        if (!isValidDiscordInvite(link)) return fail(language, "clan.discord.invalid-link")

        val invite = normalizeDiscordInvite(link)
        clan.setDiscordInvite(invite)
        return answer(language, "clan.discord.set", "link" to invite)
    }

    suspend fun changeColor(player: UUID, update: ClanTagColorUpdate, language: String): CommandOutcome {
        val clan = clanOf(player) ?: return fail(language, "clan.common.not-in-clan")
        if (!clan.hasMemberPermission(player, ClanPermission.OPTIONS_TAG_COLOR)) {
            return fail(language, "clan.color.no-permission")
        }

        clan.changeClanTagColor(update)
        return answer(language, "clan.color.changed")
    }

    // endregion

    // region admin

    suspend fun reload(language: String): CommandOutcome {
        val millis = measureTimeMillis { ConfigStore.reloadFeature(ClanClient.FEATURE) }
        return reply(CommandMessages.configReloaded(ClanClient.FEATURE, millis, language))
    }

    suspend fun invalidateCaches(language: String): CommandOutcome {
        ClanCaches.invalidateAll()
        return answer(language, "clan.admin.caches-invalidated")
    }

    suspend fun adminDelete(clan: Clan, language: String): CommandOutcome {
        val name = ClanComponents.renderClanInformationHover(clan, language, withInvite = false)

        return if (clan.delete()) {
            answer(language, "clan.admin.deleted", "clan" to name)
        } else {
            fail(language, "clan.admin.delete-failed", "clan" to name)
        }
    }

    // endregion
}
