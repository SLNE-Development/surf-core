package dev.slne.surf.core.api.clan.member

import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.permission.ClanPermission
import java.time.OffsetDateTime
import java.util.*
import org.jetbrains.annotations.ApiStatus

/**
 * Read-only view of a clan member.
 *
 * This interface provides immutable access to a member's basic information and permissions
 * without allowing modifications.
 *
 * @see ClanMember
 */
@ApiStatus.NonExtendable
public interface ClanMemberView {
    /**
     * The unique identifier of this clan member.
     */
    public val uuid: UUID

    /**
     * The role of this member within the clan.
     *
     * @see ClanMemberRole
     */
    public val role: ClanMemberRole

    /**
     * The UUID of the member who added this member to the clan.
     *
     * Returns `null` if the member is the clan founder or if the information is not available.
     */
    public val addedBy: UUID?

    /**
     * When this member was last online anywhere on the network.
     *
     * Falls back to the date the member joined the clan when the network has no record of them,
     * so this is never `null`.
     */
    public val lastActiveAt: OffsetDateTime

    /**
     * Whether this member was online within [Clan.INACTIVE_AFTER].
     */
    public val isActive: Boolean get() = isActiveAt(OffsetDateTime.now())

    /**
     * Whether this member was online within [Clan.INACTIVE_AFTER] as measured from [now].
     *
     * Callers that classify several members at once should pass a single [now], so that the result is
     * one consistent snapshot instead of each member asking the clock separately.
     *
     * The comparison is inclusive to match the microservice, which orders clans by
     * `coalesce(last_seen, created_at) >= cutoff` — the same rule must not use two different
     * operators on the two sides.
     */
    public fun isActiveAt(now: OffsetDateTime): Boolean

    /**
     * Checks whether this member has the specified permission based on their role.
     *
     * @param clanPermission the permission to check
     * @return `true` if the member has the permission, `false` otherwise
     */
    public fun hasPermission(clanPermission: ClanPermission): Boolean
}