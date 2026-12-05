package dev.slne.surf.core.api.clan.clan

import dev.slne.surf.core.api.clan.invite.ClanInviteView
import dev.slne.surf.core.api.clan.member.ClanMemberView
import dev.slne.surf.core.api.clan.permission.ClanPermission
import java.time.OffsetDateTime
import java.util.*
import net.kyori.adventure.text.Component
import org.jetbrains.annotations.ApiStatus

/**
 * Read-only view of a clan.
 *
 * This interface provides immutable access to a clan's information and members
 * without allowing modifications.
 *
 * @see Clan
 */
@ApiStatus.NonExtendable
public interface ClanView {
    /**
     * The unique identifier of this clan.
     */
    public val uuid: UUID

    /**
     * The full name of this clan.
     */
    public val name: String

    /**
     * The short tag identifier of this clan, typically 3-4 characters.
     */
    public val tag: String

    /**
     * The UUID of the player who created this clan.
     */
    public val createdByUuid: UUID

    /**
     * The optional description text of this clan.
     *
     * Returns `null` if no description has been set.
     */
    public val description: String?

    /**
     * The Discord invite link for this clan.
     *
     * Returns `null` if no Discord invite has been set.
     */
    public val discordInvite: String?

    public val clanTagColor: ClanTagColor?

    /**
     * An immutable set of all members in this clan.
     */
    public val members: Set<ClanMemberView>

    /**
     * The number of members that were online within [Clan.INACTIVE_AFTER].
     *
     * This is what all member thresholds count, so that inviting players who never play again does
     * not unlock anything.
     */
    public val activeMemberCount: Int

    /**
     * The timestamp when this clan was last updated.
     */
    public val updatedAt: OffsetDateTime

    /**
     * The timestamp when this clan was created.
     */
    public val createdAt: OffsetDateTime

    /**
     * Retrieves all pending invitations sent by this clan.
     *
     * @return a set of pending invitations, or an empty set if none exist
     */
    public suspend fun getPendingInvites(): Set<ClanInviteView>

    /**
     * Checks if a player is a member of this clan.
     *
     * @param uuid the UUID of the player to check
     * @return `true` if the player is a member, `false` otherwise
     */
    public fun isMember(uuid: UUID): Boolean

    /**
     * Checks if a member has a specific permission based on their role.
     *
     * @param uuid the UUID of the member to check
     * @param permission the permission to verify
     * @return `true` if the member has the permission, `false` otherwise
     */
    public fun hasMemberPermission(uuid: UUID, permission: ClanPermission): Boolean

    /**
     * Retrieves a specific member of this clan.
     *
     * @param uuid the UUID of the member
     * @return the [ClanMemberView] if found, or `null` if the player is not a member
     */
    public fun getMember(uuid: UUID): ClanMemberView?

    /**
     * Creates a formatted component displaying the clan's tag using bitmap fonts.
     *
     * This method converts the clan tag into a component using a bitmap font provider,
     * with the configured clan tag color applied to the rendered text.
     *
     * @return a component representing the clan tag with bitmap font rendering
     */
    public fun getRichClanTag(): Component

    /**
     * Renders the clan tag with a minimum member requirement check.
     *
     * This method returns the formatted clan tag only if the clan meets certain criteria:
     * - The tag must not be blank
     * - The clan must have at least [minSize] *active* members, OR the tag must be whitelisted
     *
     * If these conditions are not met, an empty component is returned. This is typically used
     * to prevent small or new clans from displaying tags until they reach a certain size.
     *
     * @param minSize the minimum number of active members required for the tag to be displayed
     * @return the formatted clan tag component if criteria are met, otherwise an empty component
     */
    public fun renderClanTag(minSize: Int): Component

    /** [renderClanTag] without a minimum size. */
    public fun renderClanTag(): Component = renderClanTag(0)

    public fun broadcast(message: Component)
    public fun getClanTagColorOrDefault(): ClanTagColor = clanTagColor ?: Clan.DEFAULT_CLAN_TAG_COLORS
}