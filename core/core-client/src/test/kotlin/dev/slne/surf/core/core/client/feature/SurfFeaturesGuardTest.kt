package dev.slne.surf.core.core.client.feature

import dev.slne.surf.core.api.feature.FeatureDisabledException
import dev.slne.surf.core.api.feature.SurfFeatures
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SurfFeaturesGuardTest {
    interface ExampleApi {
        fun name(): String
        suspend fun load(): Int
    }

    private val guarded = SurfFeatures.guard("tab", ExampleApi::class.java, object : ExampleApi {
        override fun name() = "tab"
        override suspend fun load() = 42
    })

    @AfterEach
    fun reset() = SurfFeatures.install("unknown", emptySet(), emptySet())

    @Test
    fun `calls pass while the feature runs`() = runBlocking {
        SurfFeatures.install("lobby01", setOf("tab"), emptySet())
        assertEquals("tab", guarded.name())
        assertEquals(42, guarded.load())
    }

    @Test
    fun `every call throws when the feature is off`() {
        SurfFeatures.install("lobby01", setOf("chat"), setOf("tab"))
        val e = assertThrows<FeatureDisabledException> { guarded.name() }
        assertEquals("tab is disabled on lobby01", e.message)
        assertThrows<FeatureDisabledException> { runBlocking { guarded.load() } }
        // toString/equals/hashCode stay usable (logging, collections).
        guarded.toString()
    }
}
