package dev.slne.surf.core.core.client.contentcreator.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.api.connection.impl.TwitchConnection
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.util.*
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class LiveStateDebugCommandTest {
    private val player = UUID.randomUUID()

    @BeforeEach
    fun loadTranslations() {
        TestTranslations.load()
    }

    @AfterEach
    fun clear() {
        ContentCreatorService.clear()
    }

    @Test
    fun `reports the new state`() {
        assertTrue(
            LiveStateDebugCommand.stateChangedMessage(PlatformState.ONLINE, "de").plain()
                .endsWith("Der Live-Status wurde erfolgreich auf ONLINE gesetzt.")
        )
        assertTrue(
            LiveStateDebugCommand.stateChangedMessage(PlatformState.OFFLINE, "de").plain()
                .endsWith("Der Live-Status wurde erfolgreich auf OFFLINE gesetzt.")
        )
        assertTrue(
            LiveStateDebugCommand.stateChangedMessage(PlatformState.ONLINE, "en").plain()
                .endsWith("The live status was set to ONLINE.")
        )
    }

    @Test
    fun `a player without a link is told in their language`() = runBlocking {
        ContentCreatorService.beginSession(player)
        val messages = mutableListOf<Component>()
        val audience = object : Audience {
            override fun sendMessage(message: Component) {
                messages += message
            }
        }

        LiveStateDebugCommand.setTwitchState(audience, player, PlatformState.ONLINE) { }

        assertTrue(messages.single().plain().endsWith("Du bist nicht mit Twitch verbunden."))
    }

    @Test
    fun `a link made while online is read again before the state is set`() = runBlocking {
        ContentCreatorService.beginSession(player)
        var loads = 0

        LiveStateDebugCommand.setTwitchState(Audience.empty(), player, PlatformState.ONLINE) { uuid ->
            loads++
            ContentCreatorService.cacheCreator(uuid, TwitchConnection("devadmintest", 123L))
        }

        assertEquals(1, loads)
        val platform = ContentCreatorService.getContentCreator(player)?.getStreamingPlatform(PlatformType.TWITCH)
        assertEquals(PlatformState.ONLINE, platform?.state)
    }

    @Test
    fun `a cached creator is not read again`() = runBlocking {
        ContentCreatorService.beginSession(player)
        ContentCreatorService.cacheCreator(player, TwitchConnection("devadmintest", 123L))
        var loads = 0

        LiveStateDebugCommand.setTwitchState(Audience.empty(), player, PlatformState.ONLINE) { loads++ }

        assertEquals(0, loads)
    }

    @Test
    fun `a player without a link stays unconnected`() = runBlocking {
        ContentCreatorService.beginSession(player)

        LiveStateDebugCommand.setTwitchState(Audience.empty(), player, PlatformState.ONLINE) { uuid ->
            ContentCreatorService.cacheCreator(uuid, null)
        }

        assertNull(ContentCreatorService.getContentCreator(player))
    }
}
