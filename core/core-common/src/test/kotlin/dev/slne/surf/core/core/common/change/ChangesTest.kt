package dev.slne.surf.core.core.common.change

import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChangesTest {
    @Test
    fun `parses a message with type and extra fields`() {
        val message = ChangeMessages.parse("""{"type":"config","feature":"tab","scope":"server:lobby01","keys":["header"],"x":1}""")!!
        assertEquals("config", message.type)
        assertEquals("tab", message.string("feature"))
        assertEquals("server:lobby01", message.string("scope"))
        assertEquals(listOf("header"), message.strings("keys"))
        assertNull(message.strings("missing"))
    }

    @Test
    fun `rejects what is not a typed object`() {
        assertNull(ChangeMessages.parse("not json"))
        assertNull(ChangeMessages.parse("[1,2]"))
        assertNull(ChangeMessages.parse("""{"feature":"tab"}"""))
        assertNull(ChangeMessages.parse("""{"type":1}"""))
        assertNull(ChangeMessages.parse("""{"type":""}"""))
    }

    @Test
    fun `typed builders produce the documented shape`() {
        assertEquals(
            """{"type":"config","feature":"tab","scope":"global","keys":["header","footer"]}""",
            ChangeTypes.config("tab", "global", listOf("header", "footer")).toString()
        )
        assertEquals("""{"type":"config","feature":"tab","scope":"global"}""", ChangeTypes.config("tab", "global").toString())
        assertEquals("""{"type":"features","scope":"category:lobby"}""", ChangeTypes.features("category:lobby").toString())
        assertEquals(
            """{"type":"translation","language":"en","keys":["friends.add.sent"]}""",
            ChangeTypes.translation("en", listOf("friends.add.sent")).toString()
        )
        assertEquals("""{"type":"translation","language":"de"}""", ChangeTypes.translation("de").toString())
    }

    @Test
    fun `dispatch reaches only handlers of the type`() {
        val received = CompletableFuture<ChangeMessage>()
        val subscription = Changes.subscribe("test-dispatch") { received.complete(it) }
        val other = Changes.subscribe("test-other") { error("must not be called") }
        try {
            Changes.dispatch("""{"type":"test-dispatch","value":"a"}""")
            assertEquals("a", received.get(5, TimeUnit.SECONDS).string("value"))
        } finally {
            subscription.unsubscribe()
            other.unsubscribe()
        }
    }
}
