package dev.slne.surf.core.api.join

import java.util.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class JoinRequirementsTest {
    private val attempt = object : JoinAttempt {
        override val uuid: UUID = UUID.randomUUID()
        override val name = "Tester"
        override val server = "lobby01"
        override suspend fun hasPermission(permission: String) = false
    }

    @AfterEach
    fun cleanUp() {
        JoinRequirements.ids.forEach(JoinRequirements::unregister)
    }

    @Test
    fun `allows when nothing is registered`() = runBlocking {
        assertNull(JoinRequirements.check(attempt))
    }

    @Test
    fun `allows when every requirement allows`() = runBlocking {
        JoinRequirements.register("a") { null }
        JoinRequirements.register("b") { null }

        assertNull(JoinRequirements.check(attempt))
    }

    @Test
    fun `first refusing requirement in registration order wins`() = runBlocking {
        JoinRequirements.register("allow") { null }
        JoinRequirements.register("first") { Component.text("first") }
        JoinRequirements.register("second") { Component.text("second") }

        assertEquals(JoinDenial("first", Component.text("first")), JoinRequirements.check(attempt))
    }

    @Test
    fun `replacing a requirement keeps its position`() = runBlocking {
        JoinRequirements.register("first") { null }
        JoinRequirements.register("second") { Component.text("second") }
        JoinRequirements.register("first") { Component.text("replaced") }

        assertEquals(listOf("first", "second"), JoinRequirements.ids)
        assertEquals("first", JoinRequirements.check(attempt)?.requirementId)
    }

    @Test
    fun `unregistered requirement no longer refuses`() = runBlocking {
        JoinRequirements.register("gate") { Component.text("closed") }
        JoinRequirements.unregister("gate")

        assertNull(JoinRequirements.check(attempt))
    }

    @Test
    fun `throwing requirement refuses the join`() = runBlocking {
        JoinRequirements.register("broken") { error("database down") }
        JoinRequirements.register("later") { null }

        val denial = JoinRequirements.check(attempt)
        assertNotNull(denial)
        assertEquals("broken", denial!!.requirementId)
    }

    @Test
    fun `requirement timing out refuses the join`() = runBlocking {
        JoinRequirements.register("slow") { withTimeout(1) { delay(1_000); null } }

        assertEquals("slow", JoinRequirements.check(attempt)?.requirementId)
    }

    @Test
    fun `requirement sees the attempt`() = runBlocking {
        JoinRequirements.register("server") { if (it.server == "lobby01") Component.text("no") else null }

        assertEquals("server", JoinRequirements.check(attempt)?.requirementId)
    }
}
