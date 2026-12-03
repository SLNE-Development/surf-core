package dev.slne.surf.core.launcher.server.updater.version

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VersionTest {
    private fun v(value: String) = requireNotNull(Version.parse(value)) { "not a version: $value" }

    @Test
    fun `a leading v and build metadata are dropped`() {
        assertEquals("3.0.9", v("v3.0.9").normalized)
        assertEquals("3.0.9-rc.1", v("3.0.9-rc.1+build.5").normalized)
    }

    @Test
    fun `text that is no version is rejected`() {
        assertNull(Version.parse(""))
        assertNull(Version.parse("latest"))
        assertNull(Version.parse("3.0.x"))
    }

    @Test
    fun `numeric components compare as numbers, missing ones as zero`() {
        assertTrue(v("3.0.10") > v("3.0.9"))
        assertEquals(0, v("3.0").compareTo(v("3.0.0")))
        assertTrue(v("10.0.0") > v("9.99.99"))
    }

    @Test
    fun `a prerelease comes before its release`() {
        assertTrue(v("3.1.0-rc.1") < v("3.1.0"))
        assertTrue(v("3.1.0").isPrerelease.not())
        assertTrue(v("3.1.0-beta").isPrerelease)
    }

    @Test
    fun `prerelease stages are ordered snapshot, alpha, beta, rc`() {
        val ordered = listOf("3.1.0-snapshot", "3.1.0-alpha", "3.1.0-beta", "3.1.0-rc", "3.1.0").map(::v)

        assertEquals(ordered, ordered.shuffled(java.util.Random(7)).sorted())
    }

    @Test
    fun `prerelease numbers compare numerically and a longer prerelease wins a tie`() {
        assertTrue(v("3.1.0-rc.10") > v("3.1.0-rc.2"))
        assertTrue(v("3.1.0-rc.1.1") > v("3.1.0-rc.1"))
        assertFalse(v("3.1.0-RC.1") > v("3.1.0-rc.1"))
    }
}
