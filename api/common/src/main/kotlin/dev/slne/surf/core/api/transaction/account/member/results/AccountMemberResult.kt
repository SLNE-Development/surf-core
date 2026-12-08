package dev.slne.surf.core.api.transaction.account.member.results

/**
 * Represents the result of an account member modification operation.
 *
 * This result is returned when adding or removing members from an account.
 */
public enum class AccountMemberResult {

    /**
     * The operation completed successfully.
     */
    SUCCESS,

    /**
     * The operation did not change anything.
     *
     * This typically means the target was already in the desired state
     * (e.g. adding an existing member or removing a non-member).
     */
    NOTHING_CHANGED,

    /**
     * The account on which the operation was attempted could not be found.
     */
    ACCOUNT_NOT_FOUND,

    /**
     * The executor is not the owner of the account; only the owner may change its members.
     */
    NOT_OWNER;
}
