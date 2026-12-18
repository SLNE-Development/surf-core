package dev.slne.surf.core.api.clan.invite

import kotlinx.serialization.Serializable

/**
 * Represents the result of attempting to invite a player to a clan.
 *
 * This sealed interface provides various outcomes when trying to send a clan invitation,
 * including success cases and different failure scenarios.
 *
 * @see ClanInvite
 */
@Serializable
public sealed interface ClanInviteResult {
    /**
     * Indicates that the invitation was successfully sent.
     *
     * @property invite the newly created invitation
     */
    @Serializable
    public data class Success(val invite: ClanInvite) : ClanInviteResult

    /**
     * Indicates that the player already has a pending invitation from this clan.
     */
    @Serializable
    public data object AlreadyInvited : ClanInviteResult

    /**
     * Indicates that the player is already a member of this or another clan.
     */
    @Serializable
    public data object AlreadyInClan : ClanInviteResult

    /**
     * Indicates that the player has disabled receiving clan invitations, or ignores the inviter
     * (deliberately not told apart, so the inviter cannot see that they are ignored).
     */
    @Serializable
    public data object InvitationsDisabled : ClanInviteResult
}