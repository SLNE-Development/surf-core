package dev.slne.surf.core.microservice.connection.repository

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AccountNamesTest {
    @Test
    fun `a failed lookup answers the id once and is not cached`() = runBlocking {
        val calls = AtomicInteger()
        val names = AccountNames { id ->
            if (calls.incrementAndGet() == 1) error("ivr.fi unreachable") else "login_$id"
        }

        assertEquals("42", names.nameOrId(42))
        assertEquals("login_42", names.nameOrId(42))
        assertEquals("login_42", names.nameOrId(42))
        assertEquals(2, calls.get(), "the name is cached once fetched")
    }
}
