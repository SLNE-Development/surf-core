package dev.slne.surf.core.core.client.chat.processor.pre.validate

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.chat.message.MessageValidationError
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.TestTranslations
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ChatRejectionMessagesTest {
    private val json = GsonComponentSerializer.gson()
    private val errorPrefix = json.serialize(buildText { appendErrorPrefix() }.children().first())
    private val warningPrefix = json.serialize(buildText { appendWarningPrefix() }.children().first())

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    private val allKeys = listOf(
        ChatRejectionMessages.DISALLOWED_LINK,
        ChatRejectionMessages.ILLEGAL_CHARACTERS,
        ChatRejectionMessages.REPEATED,
        ChatRejectionMessages.TOO_FAST,
        ChatRejectionMessages.validationFailed(MessageValidationError.EmptyContent()),
        ChatRejectionMessages.validationFailed(MessageValidationError.TooManyCaps()),
        ChatRejectionMessages.validationFailed(MessageValidationError.AutoDisabled()),
        ChatRejectionMessages.validationFailed(MessageValidationError.ChatDisabled()),
    )

    private fun allRejections(language: String): List<Component> =
        allKeys.map { SurfTranslations.translate(language, it) }

    @Test
    fun `the prefixes differ`() {
        assertFalse(errorPrefix == warningPrefix)
    }

    @Test
    fun `every rejection of a chat message starts with the error prefix`() {
        for (language in listOf("de", "en")) {
            for (message in allRejections(language)) {
                val rendered = json.serialize(message)
                assertTrue(rendered.contains(errorPrefix), "no error prefix in $rendered")
                assertFalse(rendered.contains(warningPrefix), "warning prefix in $rendered")
            }
        }
    }

    @Test
    fun `every rejection has a text in both languages`() {
        for (key in allKeys) {
            assertFalse(SurfTranslations.translate("de", key).plain().contains(key), "no German text for $key")
            assertFalse(SurfTranslations.translate("en", key).plain().contains(key), "no English text for $key")
        }
    }

    @Test
    fun `the validation errors read as before in German and in English for English clients`() {
        val key = ChatRejectionMessages.validationFailed(MessageValidationError.TooManyCaps())

        assertTrue(
            SurfTranslations.translate("de", key).plain().endsWith("Deine Nachricht enthält zu viele Großbuchstaben.")
        )
        assertTrue(
            SurfTranslations.translate("en", key).plain().endsWith("Your message contains too many capital letters.")
        )
        assertEquals(
            SurfTranslations.translate("de", ChatRejectionMessages.DISALLOWED_LINK).plain().substringBefore("Deine"),
            SurfTranslations.translate("en", ChatRejectionMessages.DISALLOWED_LINK).plain().substringBefore("Your"),
        )
    }
}
