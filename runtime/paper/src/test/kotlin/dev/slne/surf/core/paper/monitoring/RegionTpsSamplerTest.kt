package dev.slne.surf.core.paper.monitoring

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RegionTpsSamplerTest {
    private var now = 0L
    private val sampler = RegionTpsSampler { now }

    private fun advanceSeconds(seconds: Double) {
        now += (seconds * 1_000_000_000).toLong()
    }

    @Test
    fun `without regions the server counts as full speed`() {
        assertEquals(20.0, sampler.lowest())
    }

    @Test
    fun `a region beating every second runs at 20 tps`() {
        sampler.beat("a")
        advanceSeconds(1.0)
        sampler.beat("a")
        assertEquals(20.0, sampler.lowest(), 0.001)
    }

    @Test
    fun `the slowest region decides`() {
        sampler.beat("fast")
        sampler.beat("slow")
        advanceSeconds(1.0)
        sampler.beat("fast")
        advanceSeconds(1.0)
        sampler.beat("fast")
        sampler.beat("slow")
        assertEquals(10.0, sampler.lowest(), 0.001)
    }

    @Test
    fun `a stalled region counts before it beats again`() {
        sampler.beat("a")
        advanceSeconds(1.0)
        sampler.beat("a")
        advanceSeconds(4.0)
        assertEquals(5.0, sampler.lowest(), 0.001)
    }

    @Test
    fun `a forgotten region no longer counts`() {
        sampler.beat("a")
        advanceSeconds(2.0)
        sampler.beat("a")
        sampler.forget("a")
        assertEquals(20.0, sampler.lowest())
    }

    @Test
    fun `the averages move towards the lowest value`() {
        sampler.beat("a")
        advanceSeconds(2.0)
        sampler.beat("a")
        repeat(600) { sampler.sample(1.0) }
        assertEquals(10.0, sampler.average(0), 0.01)
        val fiveMinutes = sampler.average(1)
        assert(fiveMinutes in 10.0..20.0) { "5m average $fiveMinutes" }
    }
}
