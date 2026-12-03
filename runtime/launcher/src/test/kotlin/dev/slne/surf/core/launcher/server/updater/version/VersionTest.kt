package dev.slne.surf.core.launcher.server.updater.version

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VersionTest {
    private fun v(value: String) = checkNotNull(Version.parse(value)) { value }

    @Test
    fun `core components compare numerically and missing ones count as zero`() {
        assertTrue(v("1.10.0") > v("1.9.9"))
        assertEquals(0, v("1.2").compareTo(v("1.2.0")))
        assertEquals(v("1.2"), v("1.2.0"))
        assertEquals(v("1.2").hashCode(), v("1.2.0").hashCode())
        assertEquals(v("v3.0.0"), v("3.0.0"))
    }

    @Test
    fun `release is newer than its pre-releases`() {
        assertTrue(v("3.0.0") > v("3.0.0-rc.1"))
        assertTrue(v("3.0.0") > v("3.0.0-SNAPSHOT"))
    }

    @Test
    fun `stage ranking keeps snapshot below alpha below beta below rc`() {
        val ordered = listOf("1.0.0-snapshot", "1.0.0-alpha", "1.0.0-beta", "1.0.0-rc", "1.0.0").map(::v)
        assertEquals(ordered, ordered.shuffled().sorted())
    }

    @Test
    fun `glued stage numbers read like dotted ones`() {
        assertEquals(v("1.0.0-rc.1"), v("1.0.0-rc1"))
        assertTrue(v("1.0.0-rc1") > v("1.0.0-alpha"))
        assertTrue(v("1.0.0-beta2") > v("1.0.0-beta.1"))
        assertTrue(v("1.0.0-rc2") > v("1.0.0-rc1"))
    }

    @Test
    fun `numeric pre-release identifiers are lower than text`() {
        assertTrue(v("1.0.0-alpha.1") < v("1.0.0-alpha.beta"))
        assertTrue(v("1.0.0-alpha") < v("1.0.0-alpha.1"))
    }

    @Test
    fun `minecraft line qualified versions are not pre-releases`() {
        val lineVersion = v("1.21.11-2.77.0")
        assertEquals("1.21.11", lineVersion.line)
        assertFalse(lineVersion.isPrerelease)
        assertEquals(2, lineVersion.major.toInt())
        assertFalse(lineVersion.isSameLine(v("3.52.2")))
        assertTrue(lineVersion.isSameLine(v("1.21.11-2.78.0")))
        assertTrue(v("1.21.11-2.78.0") > lineVersion)
        assertTrue(v("1.21.11-2.78.0-SNAPSHOT").isPrerelease)
        assertTrue(v("1.21.11-2.78.0-SNAPSHOT") < v("1.21.11-2.78.0"))
    }

    @Test
    fun `plain versions have no line and a major`() {
        val plain = v("3.52.2-SNAPSHOT")
        assertNull(plain.line)
        assertTrue(plain.isPrerelease)
        assertEquals(3, plain.major.toInt())
        assertEquals("3.52.2-SNAPSHOT", plain.normalized)
    }

    @Test
    fun `build metadata is ignored and garbage is rejected`() {
        assertEquals(v("1.0.0"), v("1.0.0+build.5"))
        assertNull(Version.parse("latest"))
        assertNull(Version.parse(""))
        assertNull(Version.parse("1..0"))
    }

    // Further cases (TST-04).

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
    fun `prerelease numbers compare numerically and a longer prerelease wins a tie`() {
        assertTrue(v("3.1.0-rc.10") > v("3.1.0-rc.2"))
        assertTrue(v("3.1.0-rc.1.1") > v("3.1.0-rc.1"))
        assertFalse(v("3.1.0-RC.1") > v("3.1.0-rc.1"))
    }
}
