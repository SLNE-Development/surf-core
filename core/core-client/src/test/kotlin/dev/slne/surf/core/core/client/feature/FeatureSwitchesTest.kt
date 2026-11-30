package dev.slne.surf.core.core.client.feature

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FeatureSwitchesTest {
    private val features = listOf(
        FeatureDescriptor("core", switchable = false, dependencies = emptySet()),
        FeatureDescriptor("settings", dependencies = emptySet()),
        FeatureDescriptor("chat", dependencies = setOf("settings")),
        FeatureDescriptor("clan", dependencies = setOf("chat")),
        FeatureDescriptor("tab", dependencies = setOf("clan", "notHosted")),
        FeatureDescriptor("whitelist", enabledByDefault = false, dependencies = emptySet()),
    )

    @Test
    fun `defaults apply without switches`() {
        val decision = FeatureSwitches.decide(features, emptyMap())
        assertEquals(listOf("core", "settings", "chat", "clan", "tab"), decision.enabled)
        assertEquals(listOf("whitelist"), decision.switchedOff)
        assertEquals(emptyMap<String, String>(), decision.refused)
    }

    @Test
    fun `switching off cascades to dependents`() {
        val decision = FeatureSwitches.decide(features, mapOf("settings" to false, "whitelist" to true))
        assertEquals(listOf("core", "whitelist"), decision.enabled)
        assertEquals(listOf("settings"), decision.switchedOff)
        assertEquals(mapOf("chat" to "settings", "clan" to "chat", "tab" to "clan"), decision.refused)
    }

    @Test
    fun `the core cannot be switched off`() {
        val decision = FeatureSwitches.decide(features, mapOf("core" to false, "tab" to false))
        assertEquals(listOf("core", "settings", "chat", "clan"), decision.enabled)
        assertEquals(setOf("tab", "whitelist"), decision.disabled)
    }
}
