package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.common.server.SurfServerData
import java.time.OffsetDateTime
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CategoryTargetsTest {
    private fun server(name: String, maxPlayers: Int = 10, state: SurfServerState = SurfServerState.RUNNING) =
        SurfServerData(name, name, "lobby", UUID.randomUUID(), state, maxPlayers, OffsetDateTime.now())

    @Test
    fun `picks the joinable server with the fewest players and a free slot`() {
        val counts = mapOf("a" to 5, "b" to 2, "c" to 0)
        val picked = CategoryTargets.pick(
            listOf(server("a"), server("b"), server("c", state = SurfServerState.STARTING)),
            { counts.getValue(it) },
        )
        assertEquals("b", picked?.name)
    }

    @Test
    fun `skips full servers, but falls back to the emptiest one when all are full`() {
        val counts = mapOf("a" to 10, "b" to 3)
        assertEquals("b", CategoryTargets.pick(listOf(server("a"), server("b", maxPlayers = 5)), { counts.getValue(it) })?.name)
        assertEquals("b", CategoryTargets.pick(listOf(server("a", maxPlayers = 10), server("b", maxPlayers = 3)), { counts.getValue(it) })?.name)
    }

    @Test
    fun `ties go to the smaller name and nothing joinable gives null`() {
        assertEquals("a", CategoryTargets.pick(listOf(server("b"), server("a")), { 0 })?.name)
        assertNull(CategoryTargets.pick(listOf(server("a", state = SurfServerState.STOPPING)), { 0 }))
        assertNull(CategoryTargets.pick(emptyList(), { 0 }))
    }
}
