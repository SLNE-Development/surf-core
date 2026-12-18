package dev.slne.surf.monitoring.error

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class CaptureHooksTest {
    @Test
    fun `codes are eight upper case characters`() {
        val code = SurfErrorReporter.report(RuntimeException("x"), Capture.COMMAND)

        assertTrue(Regex("[0-9A-F]{8}").matches(code), code)
    }

    @Test
    fun `a throwable reported twice keeps its first code`() {
        val failure = RuntimeException("x")
        val first = SurfErrorReporter.reportDetailed(failure, Capture.COMMAND)
        val second = SurfErrorReporter.reportDetailed(failure, Capture.LOG)

        assertFalse(first.duplicate)
        assertTrue(second.duplicate)
        assertEquals(first.code, second.code)
    }

    @Test
    fun `a wrapper around a reported throwable is a duplicate`() {
        val failure = RuntimeException("x")
        val code = SurfErrorReporter.report(failure, Capture.LISTENER)

        val wrapped = SurfErrorReporter.reportDetailed(RuntimeException("Could not pass event", failure), Capture.LOG)

        assertTrue(wrapped.duplicate)
        assertEquals(code, wrapped.code)
    }

    @Test
    fun `an ignored lost connection is still reported when it fails a command`() {
        val refused = java.net.ConnectException("Connection refused").apply { stackTrace = emptyArray() }
        SurfErrorReporter.report(refused, Capture.LOG)

        val command = SurfErrorReporter.reportDetailed(RuntimeException("command failed", refused), Capture.COMMAND)

        assertFalse(command.duplicate)
    }

    @Test
    fun `the uncaught handler chains to the previous one and restores it`() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        val previousSaw = AtomicReference<Throwable>()
        val previous = Thread.UncaughtExceptionHandler { _, t -> previousSaw.set(t) }
        Thread.setDefaultUncaughtExceptionHandler(previous)
        try {
            val oursSaw = AtomicReference<Throwable>()
            val handler = ChainedUncaughtHandler { _, t -> oursSaw.set(t) }
            handler.install()

            val failure = RuntimeException("dies")
            val thread = Thread { throw failure }
            thread.start()
            thread.join()

            assertSame(failure, previousSaw.get())
            assertSame(failure, oursSaw.get())

            handler.restore()
            assertSame(previous, Thread.getDefaultUncaughtExceptionHandler())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }

    @Test
    fun `a failing sink does not hide the previous handler`() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        val previousSaw = AtomicReference<Throwable>()
        Thread.setDefaultUncaughtExceptionHandler { _, t -> previousSaw.set(t) }
        try {
            val handler = ChainedUncaughtHandler { _, _ -> error("reporter broken") }
            handler.install()
            val failure = RuntimeException("dies")
            Thread { throw failure }.apply { start(); join() }
            handler.restore()

            assertSame(failure, previousSaw.get())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }

    interface Greeter {
        suspend fun greet(name: String): String
        suspend fun greetLater(name: String): String
        fun plain(): Int
    }

    private class FailingGreeter(private val failure: Exception) : Greeter {
        override suspend fun greet(name: String): String = throw failure
        override suspend fun greetLater(name: String): String {
            delay(10)
            throw failure
        }

        override fun plain(): Int = 7
    }

    @Test
    fun `rpc failures are reported before and after suspension`() = runBlocking {
        val immediate = IllegalArgumentException("now")
        val later = IllegalArgumentException("later")

        val direct = ReportingRpcService.wrap<Greeter>(FailingGreeter(immediate), "test")
        // Coroutines may hand back a copy with a recovered stack trace, hence the message.
        assertEquals("now", assertThrows<IllegalArgumentException> { runBlocking { direct.greet("a") } }.message)
        assertTrue(SurfErrorReporter.reportDetailed(immediate, Capture.LOG).duplicate)

        val suspended = ReportingRpcService.wrap<Greeter>(FailingGreeter(later), "test")
        assertEquals("later", assertThrows<IllegalArgumentException> { runBlocking { suspended.greetLater("a") } }.message)
        assertTrue(SurfErrorReporter.reportDetailed(later, Capture.LOG).duplicate)

        assertEquals(7, suspended.plain())
    }
}
