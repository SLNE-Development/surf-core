package dev.slne.surf.core.api.clan.clan

import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.invite.ClanInviteResult
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.ClanMemberAddResult
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import java.util.*
import kotlin.time.Duration.Companion.days
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import org.jetbrains.annotations.ApiStatus

/**
 * Represents a mutable clan with the ability to perform administrative actions.
 *
 * This interface extends [ClanView] and provides methods for managing clan members,
 * invitations, and settings.
 *
 * @see ClanView
 */
@ApiStatus.NonExtendable
interface Clan : ClanView {
    /**
     * The members of this clan as an immutable set; read the property again for the members after
     * a change (the set itself never changes).
     */
    override val members: Set<ClanMember>

    /**
     * Updates the clan's description.
     *
     * @param description the new description, or `null` to remove it
     */
    suspend fun setDescription(description: String?)

    /**
     * Updates the clan's Discord invite link.
     *
     * @param discordInvite the new Discord invite URL, or `null` to remove it
     */
    suspend fun setDiscordInvite(discordInvite: String?)

    suspend fun changeClanTagColor(update: ClanTagColorUpdate)

    /**
     * Retrieves all pending invitations sent by this clan.
     *
     * @return a set of mutable pending invitations, or an empty set if none exist
     */
    override suspend fun getPendingInvites(): Set<ClanInvite>

    /**
     * Sends a clan invitation to a player.
     *
     * @param invitee the UUID of the player to invite
     * @param invitedBy the UUID of the member sending the invitation
     * @return a [ClanInviteResult] indicating the outcome of the invitation attempt
     */
    suspend fun invite(invitee: UUID, invitedBy: UUID): ClanInviteResult

    /**
     * Revokes a pending invitation.
     *
     * @param uuid the UUID of the invited player
     * @return `true` if the invitation was successfully revoked, `false` otherwise
     */
    suspend fun revokeInvite(uuid: UUID): Boolean

    /**
     * Adds a new member to the clan.
     *
     * @param uuid the UUID of the player to add
     * @param role the initial role to assign to the new member
     * @param addedBy the UUID of the member who added this player, or `null` if added by the system
     * @return a [ClanMemberAddResult] indicating the outcome of the add operation
     */
    suspend fun addMember(uuid: UUID, role: ClanMemberRole, addedBy: UUID?): ClanMemberAddResult

    /**
     * Removes a member from the clan.
     *
     * @param member the member to remove
     * @return `true` if the member was successfully removed, `false` otherwise
     */
    suspend fun removeMember(member: ClanMember): Boolean

    /**
     * Removes a member from the clan by their UUID.
     *
     * @param uuid the UUID of the member to remove
     * @return `true` if the member was successfully removed, `false` otherwise
     */
    suspend fun removeMember(uuid: UUID): Boolean

    /**
     * Retrieves a specific member of this clan.
     *
     * @param uuid the UUID of the member
     * @return the [ClanMember] if found, or `null` if the player is not a member
     */
    override fun getMember(uuid: UUID): ClanMember?

    /**
     * Permanently deletes this clan and all associated data.
     *
     * This operation cannot be undone.
     *
     * @return `true` if the clan was successfully deleted, `false` otherwise
     */
    suspend fun delete(): Boolean

    /**
     * Returns a read-only view of this clan.
     *
     * Use this method when you need to pass clan information to code that should not
     * be able to modify the clan's data.
     *
     * @return an immutable view of this clan
     */
    fun view(): ClanView

    companion object {
        /**
         * The default color for clan tags when no custom color is set.
         */
        val DEFAULT_CLAN_TAG_BACKGROUND_COLOR: TextColor = TextColor.fromHexString("#39434f")
            ?: error("Failed to parse default clan tag background color")
        val DEFAULT_CLAN_TAG_FOREGROUND_COLOR: TextColor = TextColor.fromHexString("#f0f4f7")
            ?: error("Failed to parse default clan tag foreground color")
        val DEFAULT_CLAN_TAG_SHADOW_COLOR: ShadowColor = ShadowColor.none()

        val DEFAULT_CLAN_TAG_COLORS = ClanTagColor(
            DEFAULT_CLAN_TAG_FOREGROUND_COLOR,
            DEFAULT_CLAN_TAG_BACKGROUND_COLOR,
            DEFAULT_CLAN_TAG_SHADOW_COLOR
        )

        /**
         * The minimum number of members required before a Discord link can be set.
         */
        const val DISCORD_LINK_REQUIRED_MEMBERS = 30

        /*
         * The clan tag is shown with growing reach the more active members a clan has (a whitelisted
         * tag is always shown, see [ClanView.renderClanTag]): above the heads of its members first,
         * then in the tab list, and only established clans get it in chat. Pass these to
         * [ClanView.renderClanTag] instead of a number of your own.
         */

        /** Active members a clan needs before its tag is shown in the nametag above its members. */
        const val NAMETAG_TAG_REQUIRED_ACTIVE_MEMBERS = 1

        /** Active members a clan needs before its tag is shown behind its members in the tab list. */
        const val TAB_TAG_REQUIRED_ACTIVE_MEMBERS = 10

        /** Active members a clan needs before its tag is shown in chat (the clan placeholders). */
        const val CHAT_TAG_REQUIRED_ACTIVE_MEMBERS = 30

        /**
         * A member counts as inactive once it has not been online anywhere on the network for
         * longer than this.
         *
         * Must stay in sync with the threshold used by surf-web, which derives the same
         * distinction from `"surf-core".surf_players.last_seen`.
         */
        val INACTIVE_AFTER = 90.days

        /**
         * The minimum allowed length for a clan name.
         */
        const val MIN_NAME_LENGTH = 3

        /**
         * The maximum allowed length for a clan name.
         */
        const val MAX_NAME_LENGTH = 16

        /**
         * The minimum allowed length for a clan tag.
         */
        const val MIN_TAG_LENGTH = 3

        /**
         * The maximum allowed length for a clan tag.
         */
        const val MAX_TAG_LENGTH = 4
    }
}

suspend inline fun Clan.changeClanTagColor(
    update: ClanTagColorUpdateBuilder.() -> Unit
) = changeClanTagColor(
    ClanTagColor.update(update)
)