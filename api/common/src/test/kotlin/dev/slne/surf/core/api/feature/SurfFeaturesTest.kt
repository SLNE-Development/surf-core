package dev.slne.surf.core.api.feature

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SurfFeaturesTest {
    interface ExampleApi {
        fun answer(): Int
    }

    /** No implementation of this API exists anywhere, like `SurfVanishApi` on a platform without one. */
    interface MissingApi {
        fun answer(): Int
    }

    @Test
    fun `an api this platform does not provide throws FeatureDisabledException, not an Error`() {
        val api = requiredFeatureService<MissingApi>("test-missing")

        val exception = assertThrows<FeatureDisabledException> { api.answer() }
        assertEquals("test-missing", exception.feature)
        assertFalse(SurfFeatures.isEnabled("test-missing"), "isEnabled must tell beforehand")
    }

    @Test
    fun `the proxy of a missing api still answers equals, hashCode and toString`() {
        val api = requiredFeatureService<MissingApi>("test-missing-object")

        assertTrue(api == api)
        api.hashCode()
        assertTrue(api.toString().contains("unavailable"))
    }

    @Test
    fun `a provided api is called through`() {
        val api = SurfFeatures.guard("test-present", ExampleApi::class.java, object : ExampleApi {
            override fun answer() = 42
        })

        assertEquals(42, api.answer())
        assertTrue(SurfFeatures.isEnabled("test-present"))
    }
}
