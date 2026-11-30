package dev.slne.surf.core.core.client.nametag.service

import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.jupiter.api.Test

class NametagTeamNameTest {

    @Test
    fun `team name pairs the player with the viewer`() {
        assertEquals("red-blue", teamName("red", "blue"))
    }

    @Test
    fun `team name is scoped to a single viewer`() {
        assertNotEquals(teamName("red", "blue"), teamName("blue", "red"))
    }
}
