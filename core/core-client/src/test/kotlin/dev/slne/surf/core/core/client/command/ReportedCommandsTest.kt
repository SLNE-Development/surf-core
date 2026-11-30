package dev.slne.surf.core.core.client.command

import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.common.error.Capture
import dev.slne.surf.core.core.common.error.ErrorPlayer
import dev.slne.surf.core.core.common.error.SurfErrorReporter
import dev.slne.surf.core.i18n.Languages
import java.util.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ReportedCommandsTest {
    private class Fail(val answer: Component) : RuntimeException(PlainTextComponentSerializer.plainText().serialize(answer))
    private class ExpectedFailure : RuntimeException("expected")

    private val player = ErrorPlayer(UUID(0, 1), "Ammo")

    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    private suspend fun <T> execute(language: String = Languages.DE, block: suspend () -> T): T = runReportedCommand(
        player = player,
        command = "surfcore test",
        isExpected = { it is ExpectedFailure },
        language = { language },
        fail = { throw Fail(it) },
        block = block,
    )

    @Test
    fun `an unexpected exception answers with the code of its report`() {
        val failure = IllegalStateException("boom")

        val answer = assertThrows<Fail> { runBlocking { execute { throw failure } } }

        val code = Regex(".*Interner Fehler, Code ([0-9A-F]{8})").matchEntire(answer.message!!)?.groupValues?.get(1)
        val report = SurfErrorReporter.reportDetailed(failure, Capture.LOG)
        assertTrue(report.duplicate, "the failure was not reported")
        assertEquals(report.code, code)
        assertNotNull(answer.answer.hoverEvent(), "the answer explains the code on hover")
    }

    @Test
    fun `the answer is in the sender's language`() {
        val answer = assertThrows<Fail> { runBlocking { execute(Languages.EN) { error("boom") } } }

        assertTrue(Regex(".*Internal error, code [0-9A-F]{8}").matches(answer.message!!), answer.message)
    }

    @Test
    fun `expected command failures pass through unreported`() {
        val expected = ExpectedFailure()

        assertSame(expected, assertThrows<ExpectedFailure> { runBlocking { execute { throw expected } } })
        assertTrue(!SurfErrorReporter.reportDetailed(expected, Capture.LOG).duplicate)
    }

    @Test
    fun `cancellation passes through`() {
        assertThrows<CancellationException> { runBlocking { execute { throw CancellationException("stop") } } }
    }

    @Test
    fun `a result passes through`() {
        assertEquals(42, runBlocking { execute { 42 } })
    }
}
