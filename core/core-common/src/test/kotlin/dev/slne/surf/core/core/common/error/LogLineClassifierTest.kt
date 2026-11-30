package dev.slne.surf.core.core.common.error

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LogLineClassifierTest {
    @Test
    fun `paper listener failures`() {
        val classified = LogLineClassifier.classify("Could not pass event PlayerJoinEvent to dummy v1.0.0")

        assertEquals(Capture.LISTENER, classified.capture)
        assertEquals("PlayerJoinEvent", classified.tags["event"])
        assertEquals("dummy", classified.tags["plugin.reported"])
    }

    @Test
    fun `paper task failures`() {
        val classified = LogLineClassifier.classify("Plugin dummy v1.0.0 generated an exception while executing task 42")

        assertEquals(Capture.TASK, classified.capture)
        assertEquals("dummy", classified.tags["plugin.reported"])
        assertEquals("42", classified.tags["task"])

        val paper = LogLineClassifier.classify("Task #28 for ErrorDummy v1.0.0 generated an exception")
        assertEquals(Capture.TASK, paper.capture)
        assertEquals("ErrorDummy", paper.tags["plugin.reported"])
        assertEquals("28", paper.tags["task"])
    }

    @Test
    fun `command failures`() {
        assertEquals(Capture.COMMAND, LogLineClassifier.classify("Command exception: /surfcore core reload").capture)
        assertEquals(Capture.COMMAND, LogLineClassifier.classify("Unhandled exception executing 'hub'").capture)
        assertEquals(Capture.COMMAND, LogLineClassifier.classify("Unable to invoke command /hub for Ammo").capture)
        assertEquals(
            "dummy",
            LogLineClassifier.classify("Unhandled exception executing command 'boom' in plugin dummy v1").tags["plugin.reported"],
        )
    }

    @Test
    fun `anything else is a plain log capture`() {
        assertEquals(Capture.LOG, LogLineClassifier.classify("Something broke").capture)
        assertEquals(Capture.LOG, LogLineClassifier.classify(null).capture)
    }
}
