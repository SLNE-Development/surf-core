package dev.slne.surf.core.api.clan.invite

import dev.slne.surf.core.api.clan.clan.Clan
import java.time.OffsetDateTime
import java.util.*
import org.jetbrains.annotations.ApiStatus

/**
 * Read-only view of a clan invitation.
 *
 * This interface provides immutable access to an invitation's basic information
 * without allowing modifications or actions.
 *
 * @see ClanInvite
 */
@ApiStatus.NonExtendable
public interface ClanInviteView {
    /**
     * The UUID of the player who received this invitation.
     */
    public val invited: UUID

    /**
     * The UUID of the clan member who sent this invitation.
     */
    public val invitedBy: UUID

    /**
     * The timestamp when this invitation was created.
     */
    public val createdAt: OffsetDateTime

    /**
     * Retrieves the clan associated with this invitation.
     *
     * @return the [Clan] that sent this invitation, or `null` if the clan no longer exists
     */
    public suspend fun getClan(): Clan?

    /**
     * Retrieves the clan associated with this invitation.
     *
     * @return the [Clan] that sent this invitation
     * @throws NoSuchElementException if the clan no longer exists
     */
    public suspend fun getClanOrThrow(): Clan
}