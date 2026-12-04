package dev.slne.surf.core.core.client.join

import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class MaxPlayersRequirementTest {
    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    private fun attempt(vararg permissions: String, language: String = "de") = object : LocalizedJoinAttempt {
        override val uuid: UUID = UUID.randomUUID()
        override val name = "Tester"
        override val server = "survival01"
        override val language = language
        override suspend fun hasPermission(permission: String) = permission in permissions
    }

    private fun requirement(online: Int, max: Int, pending: Int = 0) =
        MaxPlayersRequirement({ online }, { max }, { pending })

    private fun plain(component: Component?) =
        PlainTextComponentSerializer.plainText().serialize(component!!)

    @Test
    fun `allows while there is room`() = runBlocking {
        assertNull(requirement(online = 9, max = 10).check(attempt()))
    }

    @Test
    fun `refuses when the server is full`() = runBlocking {
        val reason = requirement(online = 10, max = 10).check(attempt())

        assertEquals(MaxPlayersRequirement.serverFull("de"), reason)
        assertTrue("DER SERVER IST VOLL" in plain(reason))
        assertTrue("Alle Plätze auf diesem Server sind belegt." in plain(reason))
        assertTrue("Bitte versuche es später erneut." in plain(reason))
    }

    @Test
    fun `refuses in the language of the player`() = runBlocking {
        val reason = requirement(online = 10, max = 10).check(attempt(language = "en"))

        assertTrue("THE SERVER IS FULL" in plain(reason))
        assertTrue("All slots on this server are taken." in plain(reason))
    }

    @Test
    fun `bypass permission joins a full server`() = runBlocking {
        val bypass = attempt(CorePermissions.Player.BYPASS_MAX_PLAYERS)

        assertNull(requirement(online = 12, max = 10).check(bypass))
    }

    @Test
    fun `players on their way count as taken places`() = runBlocking {
        assertEquals(MaxPlayersRequirement.serverFull("de"), requirement(online = 8, max = 10, pending = 2).check(attempt()))
        assertNull(requirement(online = 8, max = 10, pending = 1).check(attempt()))
    }

    @Test
    fun `no limit when max players is not set`() = runBlocking {
        assertNull(requirement(online = 500, max = 0).check(attempt()))
    }
}
