package dev.slne.surf.core.core.common.transaction.account

import java.util.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountImplTest {
    private val member = UUID.randomUUID()
    private val account = AccountImpl(UUID.randomUUID(), "bank", UUID.randomUUID(), false, setOf(member))

    @Test
    fun `members and isMember read the same snapshot`() {
        assertEquals(setOf(member), account.members)
        assertTrue(account.isMember(member))
        assertFalse(account.isMember(UUID.randomUUID()))
    }

    @Test
    fun `the wire name of the members stays members`() {
        val descriptor = AccountImpl.serializer().descriptor
        assertEquals("members", descriptor.getElementName(descriptor.elementsCount - 1))
    }
}
