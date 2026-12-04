package dev.slne.surf.core.core.client.transaction.account

import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult.FailureReason
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AccountNameRulesTest {

    @Test
    fun `ordinary names are accepted`() {
        assertNull(AccountNameRules.problem("sparkonto"))
        assertNull(AccountNameRules.problem(AccountNameRules.normalize(" Mein Konto ")))
    }

    @Test
    fun `names are normalized before they are checked`() {
        assertEquals("mein_konto", AccountNameRules.normalize(" Mein Konto "))
    }

    @Test
    fun `names that parse as a uuid are rejected`() {
        assertEquals(FailureReason.NAME_IS_UUID, AccountNameRules.problem("1-2-3-4-5"))
    }

    @Test
    fun `too short and too long names are rejected`() {
        assertEquals(FailureReason.NAME_TOO_SHORT, AccountNameRules.problem("ab"))
        assertEquals(FailureReason.NAME_TOO_LONG, AccountNameRules.problem("a".repeat(33)))
        // A canonical UUID (the name of every default account) is longer than any custom name.
        assertEquals(FailureReason.NAME_TOO_LONG, AccountNameRules.problem("069a79f4-44e9-4726-a5be-fca90e38aaf5"))
    }
}
