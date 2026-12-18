package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.api.clan.member.ClanMemberView
import dev.slne.surf.core.core.client.util.resolvePlayerUuid
import dev.slne.surf.core.core.client.util.usernameOrUuid
import java.util.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** The longest description the `description` column of the clans table holds. */
const val MAX_CLAN_DESCRIPTION_LENGTH = 255

/** The role names the admin actions accept, lowest first. */
val CLAN_ROLE_NAMES: List<String> = ClanMemberRole.entries.map { it.name.lowercase() }

/** Resolves a player name to their uuid; the default lookup of the admin actions. */
internal val lookupUuid: suspend (String) -> UUID? = { resolvePlayerUuid(it) }

/** Resolves a uuid to the player's name, falling back to the uuid; the default of the admin actions. */
internal val lookupName: suspend (UUID) -> String = { usernameOrUuid(it) }

/**
 * Why the server team may not carry out an admin action on a clan; [key] is the error's
 * translation key.
 */
enum class ClanAdminError(val key: String) {
    ALREADY_HAS_ROLE("clan.admin.error.already-has-role"),
    CANNOT_DEMOTE_LAST_OWNER("clan.admin.error.cannot-demote-last-owner"),
    CANNOT_KICK_LAST_OWNER("clan.admin.error.cannot-kick-last-owner"),
    TRANSFER_NEEDS_SINGLE_OWNER("clan.admin.error.transfer-needs-single-owner"),
    TARGET_ALREADY_OWNER("clan.admin.error.target-already-owner"),
    DESCRIPTION_TOO_LONG("clan.admin.error.description-too-long"),
}

/**
 * The members holding the [ClanMemberRole.OWNER] role. A clan normally has exactly one, but the
 * server team may appoint several.
 */
fun Clan.owners(): List<ClanMember> = members.filter { it.role == ClanMemberRole.OWNER }

private fun Clan.isLastOwner(member: ClanMemberView) =
    member.role == ClanMemberRole.OWNER && owners().size == 1

/**
 * Why [member] may not be given [newRole], or `null` when they may. A clan always keeps at least
 * one owner.
 */
fun Clan.setRoleError(member: ClanMemberView, newRole: ClanMemberRole): ClanAdminError? = when {
    member.role == newRole -> ClanAdminError.ALREADY_HAS_ROLE
    newRole != ClanMemberRole.OWNER && isLastOwner(member) -> ClanAdminError.CANNOT_DEMOTE_LAST_OWNER
    else -> null
}

/** Why [member] may not be removed from this clan, or `null` when they may. */
fun Clan.kickError(member: ClanMemberView): ClanAdminError? =
    if (isLastOwner(member)) ClanAdminError.CANNOT_KICK_LAST_OWNER else null

/**
 * Why ownership may not be handed to [target], or `null` when it may. Only a clan with exactly one
 * owner can transfer, since otherwise it is unclear whose ownership is given up.
 */
fun Clan.transferOwnerError(target: ClanMemberView): ClanAdminError? = when {
    owners().size != 1 -> ClanAdminError.TRANSFER_NEEDS_SINGLE_OWNER
    target.role == ClanMemberRole.OWNER -> ClanAdminError.TARGET_ALREADY_OWNER
    else -> null
}

/**
 * Why [description] may not be stored, or `null` when it may. Too long a text is refused rather
 * than cut short.
 */
fun descriptionError(description: String): ClanAdminError? =
    if (description.length > MAX_CLAN_DESCRIPTION_LENGTH) ClanAdminError.DESCRIPTION_TOO_LONG else null

/** The role named [input], ignoring case, or `null` for an unknown name. */
fun parseClanRole(input: String): ClanMemberRole? =
    ClanMemberRole.entries.firstOrNull { it.name.equals(input, ignoreCase = true) }

/**
 * The member of [clan] named by [nameOrUuid], or `null` when nobody in [clan] matches.
 *
 * A name is resolved with a single lookup and then matched by uuid, rather than looking up the
 * name of every member. Unlike [findClanMember], this only looks inside [clan], so a player of
 * another clan is never picked up by mistake.
 */
suspend fun findMemberOf(
    clan: Clan,
    nameOrUuid: String,
    uuidOf: suspend (String) -> UUID? = lookupUuid,
): ClanMember? {
    val uuid = resolveUuid(nameOrUuid, uuidOf) ?: return null
    return clan.members.firstOrNull { it.uuid == uuid }
}

/**
 * The pending invitation of [clan] for the player named by [nameOrUuid], or `null` when there is
 * none.
 */
suspend fun findPendingInviteOf(
    clan: Clan,
    nameOrUuid: String,
    uuidOf: suspend (String) -> UUID? = lookupUuid,
): ClanInvite? {
    val uuid = resolveUuid(nameOrUuid, uuidOf) ?: return null
    return clan.getPendingInvites().firstOrNull { it.invited == uuid }
}

private suspend fun resolveUuid(nameOrUuid: String, uuidOf: suspend (String) -> UUID?): UUID? =
    runCatching { UUID.fromString(nameOrUuid) }.getOrNull() ?: uuidOf(nameOrUuid)

/** Suggestions: the names of the members of the clan tagged [tag], or none for an unknown tag. */
suspend fun memberNamesOfTag(tag: String?): Set<String> {
    val clan = clanOfTag(tag) ?: return emptySet()
    return namesOf(clan.members.map { it.uuid })
}

/**
 * Suggestions: the names of the players invited into the clan tagged [tag], or none for an
 * unknown tag.
 */
suspend fun pendingInviteeNamesOfTag(tag: String?): Set<String> {
    val clan = clanOfTag(tag) ?: return emptySet()
    return namesOf(clan.getPendingInvites().map { it.invited })
}

private suspend fun clanOfTag(tag: String?): Clan? =
    tag?.takeIf { it.isNotBlank() }?.let { SurfClanApi.findClanByTag(it) }

private suspend fun namesOf(players: List<UUID>): Set<String> = coroutineScope {
    players.map { async { usernameOrUuid(it) } }.awaitAll().toSet()
}
