package dev.slne.surf.core.api.transaction.account.result

/**
 * Represents the result of an account deletion attempt.
 */
public enum class AccountDeleteResult {

    /**
     * The account was deleted successfully.
     */
    SUCCESS,

    /**
     * The account could not be deleted because it is marked as the default account.
     */
    DEFAULT_ACCOUNT_CANNOT_BE_DELETED,

    /**
     * The account to be deleted could not be found.
     */
    ACCOUNT_NOT_FOUND,

    /**
     * The account could not be deleted because transactions were booked on it. The ledger keeps
     * every booking, so an account with a history stays.
     */
    HAS_TRANSACTIONS;
}
