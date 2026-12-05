package dev.slne.surf.core.api.transaction.account

import dev.slne.surf.core.api.transaction.account.Account.Companion.MAX_NAME_LENGTH
import dev.slne.surf.core.api.transaction.account.Account.Companion.MIN_NAME_LENGTH
import dev.slne.surf.core.api.transaction.account.member.AccountMemberOperations
import net.kyori.adventure.text.Component
import org.jetbrains.annotations.ApiStatus
import java.util.*

/**
 * An account within the transaction system.
 *
 * An [Account] holds balances for one or more currencies and has members
 * ([AccountMemberOperations]). Balances and bookings go through
 * [dev.slne.surf.core.api.transaction.SurfTransactionApi]; accounts are looked up and created
 * there as well.
 */
@ApiStatus.NonExtendable
public interface Account : AccountMemberOperations {

    /**
     * The unique identifier of this account.
     */
    public val accountId: UUID

    /**
     * The human-readable name of this account.
     *
     * The name length must be within [MIN_NAME_LENGTH] and [MAX_NAME_LENGTH].
     */
    public val name: String

    /**
     * The UUID of the account owner.
     *
     * The owner typically has full permissions on the account.
     */
    public val ownerUuid: UUID

    /**
     * Whether this account is the default account of its owner.
     */
    public val defaultAccount: Boolean

    /**
     * Returns a component representation of this account.
     *
     * This component is typically used for user-facing displays and may
     * include formatting or additional contextual information.
     *
     * @return a display component representing this account
     */
    public suspend fun asComponent(): Component

    public companion object {
        /**
         * The minimum allowed length of an account name.
         */
        public const val MIN_NAME_LENGTH: Int = 3

        /**
         * The maximum allowed length of an account name.
         */
        public const val MAX_NAME_LENGTH: Int = 32
    }
}
