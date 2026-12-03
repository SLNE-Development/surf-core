package dev.slne.surf.core.core.client.tab.service

import dev.slne.surf.api.core.event.SurfEvent
import dev.slne.surf.core.api.tab.placeholder.UpdateCondition
import dev.slne.surf.core.api.tab.placeholder.tabPlaceholder
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows

class PlaceholderRegistrationTest {

    /**
     * [SurfEvent] is sealed for Kotlin, but Java callers (or an unchecked cast) can hand in any
     * class, which the tablist cannot listen to.
     */
    @Suppress("UNCHECKED_CAST")
    private val notDispatchable = UpdateCondition.OnEvent(String::class.java as Class<SurfEvent>)

    @Test
    fun `a placeholder listening to an event nobody dispatches is rejected without a trace`() {
        val broken = tabPlaceholder(
            "registration_test",
            UpdateCondition.OnDemand + notDispatchable
        ) { Component.text("broken") }

        assertThrows<IllegalArgumentException> { TablistService.registerPlaceholder(broken) }

        val fixed = tabPlaceholder("registration_test", UpdateCondition.OnDemand) {
            Component.text("fixed")
        }

        try {
            assertDoesNotThrow("the rejected placeholder must not keep its name taken") {
                TablistService.registerPlaceholder(fixed)
            }
        } finally {
            TablistService.unregisterPlaceholder(fixed)
        }
    }
}
