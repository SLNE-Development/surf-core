package dev.slne.surf.core.microservice.friends.rpc

import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestPrivileges
import java.util.*
import kotlin.time.Duration

/**
 * The checks the microservice runs before storing a friend request, in this order: the state of
 * both players ([conflict]: [FriendRequestCreateResult.AlreadyFriends],
 * [FriendRequestCreateResult.AlreadyReceivedFriendRequest]), then ignores
 * ([FriendRequestCreateResult.Blocked]), the target's setting `friend:requests`
 * ([FriendRequestCreateResult.RequestsDisabled]) and cooldowns
 * ([FriendRequestCreateResult.OnCooldown]) ([refusal]). Each lookup runs only when the check before
 * passed. A request that is already pending is reported by the insert itself.
 */
object FriendRequestGate {
    /**
     * Why the request to [targetUuid] contradicts what is stored, or `null` if it does not. The
     * clients check the same against their synchronized lists; this catches what they could not
     * see yet (another server acting at the same moment, a list being reloaded).
     */
    suspend fun conflict(
        targetUuid: UUID,
        alreadyFriends: suspend () -> Boolean,
        targetAlreadySentRequest: suspend () -> Boolean,
    ): FriendRequestCreateResult? {
        if (alreadyFriends()) return FriendRequestCreateResult.AlreadyFriends(targetUuid)
        if (targetAlreadySentRequest()) return FriendRequestCreateResult.AlreadyReceivedFriendRequest(targetUuid)

        return null
    }

    /**
     * Why the request from the sender to [targetUuid] must not be stored, or `null` if it may be.
     *
     * - The sender ignoring the target always blocks. The target ignoring the sender does not
     *   block a team member ([FriendRequestPrivileges.ignoreExempt]).
     * - A sender with [FriendRequestPrivileges.cooldownBypass] is never on cooldown.
     */
    suspend fun refusal(
        targetUuid: UUID,
        privileges: FriendRequestPrivileges,
        senderIgnoresTarget: suspend () -> Boolean,
        targetIgnoresSender: suspend () -> Boolean,
        targetAcceptsRequests: suspend () -> Boolean,
        remainingCooldown: suspend () -> Duration?,
    ): FriendRequestCreateResult? {
        if (senderIgnoresTarget() || (!privileges.ignoreExempt && targetIgnoresSender())) {
            return FriendRequestCreateResult.Blocked(targetUuid)
        }

        if (!targetAcceptsRequests()) {
            return FriendRequestCreateResult.RequestsDisabled(targetUuid)
        }

        if (!privileges.cooldownBypass) {
            remainingCooldown()?.let { return FriendRequestCreateResult.OnCooldown(targetUuid, it) }
        }

        return null
    }
}
