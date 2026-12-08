package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.core.core.common.server.remote.RemoteRequestAuth.Verdict
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class RemoteRequestAuthTest {
    private val target = "server:lobby01"
    private val kind = ExecuteCommandServerRequest.KIND

    @BeforeEach
    fun secret() {
        RemoteRequestAuth.resetForTests("x".repeat(RemoteRequestAuth.MIN_SECRET_LENGTH).toByteArray())
    }

    @AfterEach
    fun reset() {
        RemoteRequestAuth.resetForTests(null)
    }

    @Test
    fun `a signed request is accepted once`() {
        val signature = RemoteRequestAuth.sign(kind, target, "say hi")
        assertEquals(Verdict.VALID, RemoteRequestAuth.verify(kind, target, "say hi", signature))
        assertEquals(Verdict.REPLAYED, RemoteRequestAuth.verify(kind, target, "say hi", signature))
    }

    @Test
    fun `a changed command, target or kind is rejected`() {
        val signature = RemoteRequestAuth.sign(kind, target, "say hi")
        assertEquals(Verdict.INVALID, RemoteRequestAuth.verify(kind, target, "op Steve", signature))
        assertEquals(Verdict.INVALID, RemoteRequestAuth.verify(kind, "server:lobby02", "say hi", signature))
        assertEquals(Verdict.INVALID, RemoteRequestAuth.verify(kind, "proxy:lobby01", "say hi", signature))
        assertEquals(Verdict.INVALID, RemoteRequestAuth.verify(ShutdownServerRequest.KIND, target, "say hi", signature))
    }

    @Test
    fun `unsigned, forged and old requests are rejected`() {
        assertEquals(Verdict.MISSING, RemoteRequestAuth.verify(kind, target, "op Steve", null))
        val now = System.currentTimeMillis()
        assertEquals(Verdict.INVALID, RemoteRequestAuth.verify(kind, target, "op Steve", RemoteSignature(now, "abc", "00".repeat(32))))

        val old = RemoteRequestAuth.sign(kind, target, "say hi", now = now - 60_000)
        assertEquals(Verdict.EXPIRED, RemoteRequestAuth.verify(kind, target, "say hi", old, now = now))
    }

    @Test
    fun `a different secret does not verify`() {
        val signature = RemoteRequestAuth.sign(kind, target, "say hi")
        RemoteRequestAuth.resetForTests("y".repeat(RemoteRequestAuth.MIN_SECRET_LENGTH).toByteArray())
        assertEquals(Verdict.INVALID, RemoteRequestAuth.verify(kind, target, "say hi", signature))
    }

    @Test
    fun `without a secret nothing is signed or accepted`() {
        val signature = RemoteRequestAuth.sign(kind, target, "say hi")
        assertNotNull(signature)
        RemoteRequestAuth.resetForTests(null)
        assertNull(RemoteRequestAuth.sign(kind, target, "say hi"))
        assertEquals(Verdict.DISABLED, RemoteRequestAuth.verify(kind, target, "say hi", signature))
    }
}
