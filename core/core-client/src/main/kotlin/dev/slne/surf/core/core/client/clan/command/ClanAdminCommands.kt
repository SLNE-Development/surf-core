package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.member.ClanMemberAddResult
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.client.clan.components.render
import dev.slne.surf.core.core.client.clan.notify.ClanNotifications
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.util.resolvePlayerUuid
import dev.slne.surf.core.core.client.util.usernameOrUuid
import java.time.OffsetDateTime
import java.util.*
import kotlin.coroutines.cancellation.CancellationException
import net.kyori.adventure.text.Component

/**
 * Who carries out a clan admin action. [uuid] is `null` when it comes from the console.
 */
data class ClanAdminActor(val name: String, val uuid: UUID?) {
    override fun toString() = "$name (${uuid ?: "console"})"
}

/**
 * The clan actions of the server team below `/surfcore clan`, the same on every platform. They act
 * on any clan regardless of the actor's own membership, announce changes to the clan's members and
 * answer the actor in [language].
 *
 * [nameOf] and [uuidOf] resolve player names; they are parameters so tests can do without the
 * player lookup.
 */
object ClanAdminCommands {
    private val log = logger()

    private fun fail(language: String, key: String, vararg placeholders: Pair<String, Any?>) =
        failure(SurfTranslations.translate(language, key, *placeholders))

    private fun fail(language: String, error: ClanAdminError) =
        fail(language, error.key, "max" to MAX_CLAN_DESCRIPTION_LENGTH.toString())

    private fun answer(language: String, key: String, vararg placeholders: Pair<String, Any?>) =
        reply(SurfTranslations.translate(language, key, *placeholders))

    private fun notAMember(language: String, clan: Clan, target: String) =
        fail(language, "clan.admin.error.not-a-member", "player" to target, "tag" to clan.tag)

    /** Gives the member of [clan] named by [target] the role [role], announcing it to the clan. */
    suspend fun setRole(
        actor: ClanAdminActor,
        clan: Clan,
        target: String,
        role: ClanMemberRole,
        language: String,
        nameOf: suspend (UUID) -> String = lookupName,
        uuidOf: suspend (String) -> UUID? = lookupUuid,
    ): CommandOutcome {
        val member = findMemberOf(clan, target, uuidOf) ?: return notAMember(language, clan, target)
        clan.setRoleError(member, role)?.let { return fail(language, it) }

        val oldRole = member.role
        if (!member.changeRole(role)) return fail(language, "clan.role.change-failed")

        val memberName = nameOf(member.uuid)
        ClanNotifications.broadcast(
            clan, "clan.admin.announcement.role-set",
            texts = mapOf("member" to memberName),
            roles = mapOf("old" to oldRole, "new" to role),
        )

        log.atInfo().log(
            "%s set the role of %s in clan %s (%s) from %s to %s",
            actor, member.uuid, clan.tag, clan.uuid, oldRole, role
        )

        return answer(
            language, "clan.admin.role-set",
            "member" to memberName, "tag" to clan.tag,
            "old" to oldRole.render(language), "new" to role.render(language),
        )
    }

    /**
     * Makes the member of [clan] named by [target] its owner and the previous owner a leader.
     *
     * Without an atomic API this takes two role changes. The target is promoted first, so the clan
     * briefly has two owners but never none. Should the demotion fail, both stay owners and the
     * actor is told how to finish the transfer.
     */
    suspend fun transferOwner(
        actor: ClanAdminActor,
        clan: Clan,
        target: String,
        language: String,
        nameOf: suspend (UUID) -> String = lookupName,
        uuidOf: suspend (String) -> UUID? = lookupUuid,
    ): CommandOutcome {
        val newOwner = findMemberOf(clan, target, uuidOf) ?: return notAMember(language, clan, target)
        clan.transferOwnerError(newOwner)?.let { return fail(language, it) }
        val oldOwner = clan.owners().single()

        if (!newOwner.changeRole(ClanMemberRole.OWNER)) return fail(language, "clan.role.change-failed")

        // The new owner is already stored, so a failing demotion must not abort silently: it is
        // reported like a refused one, leaving the actor to finish the transfer.
        val demoted = try {
            oldOwner.changeRole(ClanMemberRole.LEADER)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.atWarning().withCause(e).log(
                "Could not demote the previous owner %s of clan %s (%s) after %s made %s owner",
                oldOwner.uuid, clan.tag, clan.uuid, actor, newOwner.uuid
            )
            false
        }

        val newOwnerName = nameOf(newOwner.uuid)
        val oldOwnerName = nameOf(oldOwner.uuid)
        val roles = mapOf("owner-role" to ClanMemberRole.OWNER, "leader-role" to ClanMemberRole.LEADER)
        ClanNotifications.broadcast(
            clan,
            if (demoted) "clan.admin.announcement.owner-transferred" else "clan.admin.announcement.owner-added",
            texts = mapOf("owner" to newOwnerName, "old-owner" to oldOwnerName),
            roles = roles,
        )

        log.atInfo().log(
            "%s transferred ownership of clan %s (%s) from %s to %s (old owner demoted: %s)",
            actor, clan.tag, clan.uuid, oldOwner.uuid, newOwner.uuid, demoted
        )

        val placeholders = arrayOf<Pair<String, Any?>>(
            "owner" to newOwnerName, "old-owner" to oldOwnerName, "tag" to clan.tag,
            "owner-role" to ClanMemberRole.OWNER.render(language),
            "leader-role" to ClanMemberRole.LEADER.render(language),
        )
        var message = SurfTranslations.translate(
            language,
            if (demoted) "clan.admin.owner-transferred" else "clan.admin.owner-transferred-not-demoted",
            *placeholders,
        )
        if (clan.getClanTagColorOrDefault() != Clan.DEFAULT_CLAN_TAG_COLORS) {
            message = message.appendNewline()
                .append(SurfTranslations.translate(language, "clan.admin.owner-transferred-color-hint"))
        }

        return reply(message)
    }

    /** Removes the member of [clan] named by [target], announcing it to the clan. */
    suspend fun kick(
        actor: ClanAdminActor,
        clan: Clan,
        target: String,
        language: String,
        nameOf: suspend (UUID) -> String = lookupName,
        uuidOf: suspend (String) -> UUID? = lookupUuid,
    ): CommandOutcome {
        val member = findMemberOf(clan, target, uuidOf) ?: return notAMember(language, clan, target)
        clan.kickError(member)?.let { return fail(language, it) }

        val memberName = nameOf(member.uuid)
        if (!clan.removeMember(member)) return fail(language, "clan.kick.failed")

        // The removed member no longer belongs to the clan, so they are told separately.
        ClanNotifications.send(
            clan.members.map { it.uuid } + member.uuid,
            "clan.admin.announcement.kick",
            texts = mapOf("member" to memberName),
        )

        log.atInfo().log(
            "%s removed %s (%s) from clan %s (%s)",
            actor, member.uuid, member.role, clan.tag, clan.uuid
        )

        return answer(language, "clan.admin.kicked", "member" to memberName, "tag" to clan.tag)
    }

    /**
     * Adds the clanless player [player] to [clan] as [role] without an invitation, announcing it
     * to the clan.
     */
    suspend fun add(
        actor: ClanAdminActor,
        clan: Clan,
        player: UUID,
        playerName: String,
        role: ClanMemberRole,
        language: String,
    ): CommandOutcome {
        when (clan.addMember(player, role, actor.uuid)) {
            ClanMemberAddResult.AlreadyMember -> return fail(language, "clan.invite.invitee-in-clan")
            is ClanMemberAddResult.Success -> Unit
        }

        ClanNotifications.send(
            clan.members.map { it.uuid } + player,
            "clan.admin.announcement.add",
            texts = mapOf("member" to playerName),
        )

        log.atInfo().log("%s added %s to clan %s (%s) as %s", actor, player, clan.tag, clan.uuid, role)

        return answer(
            language, "clan.admin.added",
            "member" to playerName, "tag" to clan.tag, "role" to role.render(language),
        )
    }

    /** Sets the description of [clan], or removes it when [description] is `null`. */
    suspend fun setDescription(
        actor: ClanAdminActor,
        clan: Clan,
        description: String?,
        language: String,
    ): CommandOutcome {
        val text = description?.trim()?.takeIf { it.isNotEmpty() }
        text?.let(::descriptionError)?.let { return fail(language, it) }

        clan.setDescription(text)

        log.atInfo().log(
            "%s changed the description of clan %s (%s) to %s",
            actor, clan.tag, clan.uuid, text
        )

        return answer(
            language,
            if (text == null) "clan.admin.description-removed" else "clan.admin.description-set",
            "tag" to clan.tag,
        )
    }

    /**
     * Sets the Discord invite of [clan], or removes it when [link] is `null`. Unlike the player
     * command, this ignores the active member threshold.
     */
    suspend fun setDiscord(
        actor: ClanAdminActor,
        clan: Clan,
        link: String?,
        language: String,
    ): CommandOutcome {
        val trimmed = link?.trim()
        if (trimmed != null && !isValidDiscordInvite(trimmed)) return fail(language, "clan.discord.invalid-link")

        clan.setDiscordInvite(trimmed)

        log.atInfo().log(
            "%s changed the Discord invite of clan %s (%s) to %s",
            actor, clan.tag, clan.uuid, trimmed
        )

        return if (trimmed == null) {
            answer(language, "clan.admin.discord-removed", "tag" to clan.tag)
        } else {
            answer(language, "clan.admin.discord-set", "tag" to clan.tag, "link" to trimmed)
        }
    }

    /** Lists the pending invitations of [clan]: who was invited, by whom, and when. */
    suspend fun invites(
        clan: Clan,
        language: String,
        nameOf: suspend (UUID) -> String = lookupName,
    ): CommandOutcome {
        val invites = clan.getPendingInvites().sortedBy { it.createdAt }
        if (invites.isEmpty()) return answer(language, "clan.admin.invites.none", "tag" to clan.tag)

        val now = OffsetDateTime.now()
        var message: Component = SurfTranslations.translate(language, "clan.admin.invites.title", "tag" to clan.tag)
        for (invite in invites) {
            message = message.appendNewline().append(
                SurfTranslations.translate(
                    language, "clan.admin.invites.entry",
                    "invitee" to nameOf(invite.invited),
                    "inviter" to nameOf(invite.invitedBy),
                    "ago" to formatTimeAgo(invite.createdAt, now, language),
                )
            )
        }

        return reply(message)
    }

    /** Withdraws the pending invitation of [clan] for the player named by [target]. */
    suspend fun revokeInvite(
        actor: ClanAdminActor,
        clan: Clan,
        target: String,
        language: String,
        nameOf: suspend (UUID) -> String = lookupName,
        uuidOf: suspend (String) -> UUID? = lookupUuid,
    ): CommandOutcome {
        val invite = findPendingInviteOf(clan, target, uuidOf)
            ?: return fail(language, "clan.admin.error.no-pending-invite", "player" to target, "tag" to clan.tag)

        if (!clan.revokeInvite(invite.invited)) {
            return fail(language, "clan.admin.error.no-pending-invite", "player" to target, "tag" to clan.tag)
        }

        log.atInfo().log(
            "%s revoked the invitation of %s into clan %s (%s)",
            actor, invite.invited, clan.tag, clan.uuid
        )

        return answer(language, "clan.admin.invite-revoked", "player" to nameOf(invite.invited), "tag" to clan.tag)
    }
}
