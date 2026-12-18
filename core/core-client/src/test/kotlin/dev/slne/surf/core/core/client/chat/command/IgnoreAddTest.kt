package dev.slne.surf.core.core.client.chat.command

import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class IgnoreAddTest {
    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `a target who never joined the network is reported as not found`() {
        for (language in listOf("de", "en")) {
            val outcome = runBlocking {
                ChatCommands.ignoreAdd(
                    UUID.randomUUID(), UUID.randomUUID(), "NeverJoined", language, hasJoined = { false }
                )
            }

            assertEquals(
                failure(SurfTranslations.translate(language, "common.command.player-not-found")),
                outcome
            )
        }
    }
}
