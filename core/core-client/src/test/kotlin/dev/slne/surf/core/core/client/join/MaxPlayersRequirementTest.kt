package dev.slne.surf.core.core.client.join

import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MaxPlayersRequirementTest {
    private fun attempt(vararg permissions: String) = object : JoinAttempt {
        override val uuid: UUID = UUID.randomUUID()
        override val name = "Tester"
        override val server = "survival01"
        override suspend fun hasPermission(permission: String) = permission in permissions
    }

    private fun requirement(online: Int, max: Int) = MaxPlayersRequirement({ online }, { max })

    @Test
    fun `allows while there is room`() = runBlocking {
        assertNull(requirement(online = 9, max = 10).check(attempt()))
    }

    @Test
    fun `refuses when the server is full`() = runBlocking {
        assertEquals(MaxPlayersRequirement.serverFull, requirement(online = 10, max = 10).check(attempt()))
    }

    @Test
    fun `bypass permission joins a full server`() = runBlocking {
        val bypass = attempt(CorePermissions.Player.BYPASS_MAX_PLAYERS)

        assertNull(requirement(online = 12, max = 10).check(bypass))
    }

    @Test
    fun `no limit when max players is not set`() = runBlocking {
        assertNull(requirement(online = 500, max = 0).check(attempt()))
    }
}
