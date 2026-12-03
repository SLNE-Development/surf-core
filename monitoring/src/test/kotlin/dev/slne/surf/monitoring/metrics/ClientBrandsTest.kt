package dev.slne.surf.monitoring.metrics

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ClientBrandsTest {
    @Test
    fun `known brands are reduced to their name`() {
        assertEquals("vanilla", ClientBrands.normalize("vanilla"))
        assertEquals("fabric", ClientBrands.normalize("Fabric"))
        assertEquals("lunar", ClientBrands.normalize("lunarclient:v2.18.3-2451"))
        assertEquals("neoforge", ClientBrands.normalize("neoforge"))
        assertEquals("forge", ClientBrands.normalize("forge"))
        assertEquals("bedrock", ClientBrands.normalize("Geyser"))
    }

    @Test
    fun `everything else is other or unknown`() {
        assertEquals("other", ClientBrands.normalize("my-own-client 1.0"))
        assertEquals("unknown", ClientBrands.normalize(null))
        assertEquals("unknown", ClientBrands.normalize("  "))
    }
}
