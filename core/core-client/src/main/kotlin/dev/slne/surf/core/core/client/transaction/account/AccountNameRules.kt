package dev.slne.surf.core.core.client.transaction.account

import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult.FailureReason
import java.util.*

/** The rules for the names of non-default accounts. */
internal object AccountNameRules {

    /** [name] as it is stored: trimmed, spaces replaced by underscores, lower case. */
    fun normalize(name: String): String = name.trim().replace(" ", "_").lowercase()

    /**
     * Why the normalized [name] cannot be used for a new account, or `null` when it can. Names
     * that parse as a UUID are reserved: default accounts are named after their owner's UUID.
     */
    fun problem(name: String): FailureReason? = when {
        name.length < Account.MIN_NAME_LENGTH -> FailureReason.NAME_TOO_SHORT
        name.length > Account.MAX_NAME_LENGTH -> FailureReason.NAME_TOO_LONG
        runCatching { UUID.fromString(name) }.isSuccess -> FailureReason.NAME_IS_UUID
        else -> null
    }
}
