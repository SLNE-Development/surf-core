package dev.slne.surf.core.core.client.chat.ai

import dev.slne.surf.core.core.common.chat.aimoderation.ModerationCategory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class OpenAiModerationTest {
    /** A response of `POST /v1/moderations` as OpenAI documents it (omni-moderation). */
    private val response = """
        {
          "id": "modr-0",
          "model": "omni-moderation-latest",
          "results": [
            {
              "flagged": true,
              "categories": { "harassment": true, "violence": false },
              "category_scores": {
                "harassment": 0.91,
                "harassment/threatening": 0.12,
                "hate": 0.05,
                "hate/threatening": 0.01,
                "illicit": 0.002,
                "illicit/violent": 0.001,
                "self-harm": 0.0003,
                "self-harm/instructions": 0.0002,
                "self-harm/intent": 0.0001,
                "sexual": 0.03,
                "sexual/minors": 0.0004,
                "violence": 0.4,
                "violence/graphic": 0.02
              },
              "category_applied_input_types": { "harassment": ["text"] }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `every category is read from its key`() {
        val scores = OpenAiModeration.categoryScores(response)

        assertEquals(0.91, scores.getDouble(ModerationCategory.HARASSMENT))
        assertEquals(0.12, scores.getDouble(ModerationCategory.HARASSMENT_THREATENING))
        assertEquals(0.002, scores.getDouble(ModerationCategory.ILLICIT))
        assertEquals(0.0002, scores.getDouble(ModerationCategory.SELF_HARM_INSTRUCTIONS))
        assertEquals(0.0004, scores.getDouble(ModerationCategory.SEXUAL_MINORS))
        assertEquals(0.02, scores.getDouble(ModerationCategory.VIOLENCE_GRAPHIC))
        assertEquals(ModerationCategory.entries.toSet(), scores.keys)
    }

    @Test
    fun `every category has a key`() {
        assertEquals(ModerationCategory.entries.toSet(), OpenAiModeration.categoryKeys.keys)
    }

    @Test
    fun `a category missing in the response scores zero`() {
        val scores = OpenAiModeration.categoryScores("""{"results":[{"category_scores":{"hate":0.5}}]}""")

        assertEquals(0.5, scores.getDouble(ModerationCategory.HATE))
        assertEquals(0.0, scores.getDouble(ModerationCategory.VIOLENCE))
    }

    @Test
    fun `anything but one result is rejected`() {
        assertThrows<IllegalArgumentException> { OpenAiModeration.categoryScores("""{"results":[]}""") }
        assertThrows<IllegalArgumentException> { OpenAiModeration.categoryScores("""{"error":{"message":"nope"}}""") }
        assertThrows<IllegalArgumentException> { OpenAiModeration.categoryScores("<html>") }
    }

    @Test
    fun `the request carries model and input as JSON`() {
        val body = Json.parseToJsonElement(OpenAiModeration.requestBody("omni-moderation-latest", "a \"quoted\"\nline"))
            .jsonObject

        assertEquals("omni-moderation-latest", body["model"]!!.jsonPrimitive.content)
        assertEquals("a \"quoted\"\nline", body["input"]!!.jsonPrimitive.content)
    }

    @Test
    fun `the error message of an error response is extracted`() {
        assertEquals(
            "Incorrect API key provided",
            OpenAiModeration.errorMessage("""{"error":{"message":"Incorrect API key provided","type":"invalid_request_error"}}""")
        )
        assertNull(OpenAiModeration.errorMessage("Bad Gateway"))
    }

    @Test
    fun `the stored log level names stay valid`() {
        assertEquals(listOf("OFF", "ERROR", "INFO", "DEBUG"), OpenAiLogLevel.entries.map { it.name })
    }
}
