package dev.slne.surf.monitoring.api

import dev.slne.surf.monitoring.metrics.SurfMetrics
import io.micrometer.core.instrument.composite.CompositeMeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import java.time.Duration
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow

class SurfMonitoringApiTest {
    private val simple = SimpleMeterRegistry()

    @BeforeEach
    fun attach() {
        (SurfMetrics.registry as CompositeMeterRegistry).add(simple)
    }

    @AfterEach
    fun detach() {
        (SurfMetrics.registry as CompositeMeterRegistry).remove(simple)
    }

    @Test
    fun `plugin names become short metric prefixes`() {
        assertEquals("fingerprint", PluginMonitoring.slugOf("surf-fingerprint-paper"))
        assertEquals("fingerprint", PluginMonitoring.slugOf("SurfFingerprint".replace("Surf", "surf-")))
        assertEquals("luckperms", PluginMonitoring.slugOf("LuckPerms"))
        assertEquals("my_plugin", PluginMonitoring.slugOf("My Plugin!"))
        assertEquals("plugin", PluginMonitoring.slugOf("---"))
    }

    @Test
    fun `meters carry the plugin tag and the plugin prefix`() {
        val monitoring = SurfMonitoring.plugin("surf-fingerprint-paper")
        monitoring.counter("checks", "result", "success").increment()
        monitoring.counter("checks", "result", "success").increment()
        monitoring.counter("checks", "result", "failure", "plugin", "spoofed").increment()
        monitoring.timer("check.duration").record(Duration.ofMillis(20))
        monitoring.gauge("cache.size") { 42 }

        val success = simple.find("surf.fingerprint.checks").tags("result", "success", "plugin", "surf-fingerprint-paper").counter()
        assertEquals(2.0, success?.count())
        assertEquals(1.0, simple.find("surf.fingerprint.checks").tags("result", "failure", "plugin", "surf-fingerprint-paper").counter()?.count())
        assertEquals(1L, simple.find("surf.fingerprint.check.duration").timer()?.count())
        assertEquals(42.0, simple.find("surf.fingerprint.cache.size").gauge()?.value())
    }

    @Test
    fun `nothing throws, also with broken input or without log shipping`() {
        val monitoring = SurfMonitoring.plugin("")
        assertDoesNotThrow {
            monitoring.counter("", "odd").increment()
            monitoring.gauge("broken") { error("no value") }
            monitoring.event("fingerprint.checked", mapOf("result" to "success", "player" to null))
            SurfMonitoring.event("anything")
            SurfMonitoring.counter("from.caller").increment()
        }
        assertNotNull(simple.find("surf.unknown.unnamed").counter())
    }

    @Test
    fun `a plugin cannot create unlimited meters`() {
        val monitoring = SurfMonitoring.plugin("surf-flood")
        repeat(PluginMonitoring.MAX_METERS + 50) { monitoring.counter("hits", "value", it.toString()).increment() }

        assertEquals(PluginMonitoring.MAX_METERS, simple.find("surf.flood.hits").counters().size)
        assertNull(simple.find("surf.flood.hits").tag("value", (PluginMonitoring.MAX_METERS + 10).toString()).counter())
    }
}
