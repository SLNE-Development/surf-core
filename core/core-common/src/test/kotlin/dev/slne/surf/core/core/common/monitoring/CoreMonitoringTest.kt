package dev.slne.surf.core.core.common.monitoring

import dev.slne.surf.monitoring.metrics.RpcMetrics
import dev.slne.surf.monitoring.metrics.SurfMetrics
import io.micrometer.core.instrument.composite.CompositeMeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CoreMonitoringTest {
    @Test
    fun `stale targets are left out of the service discovery`() {
        val now = 100_000_000L
        fun entry(server: String, lastSeen: Long) = server to Json.encodeToString(
            MetricsTargets.Target.serializer(),
            MetricsTargets.Target("$server:9400", "surf", "paper", server, "lobby", lastSeen),
        )
        val entries = mapOf(
            entry("fresh", now - 1_000),
            entry("stale", now - MetricsTargets.STALE_AFTER_MILLIS - 1),
            "broken" to "{",
        )

        val targets = MetricsTargets.parse(entries, now)
        val sd = MetricsTargets.serviceDiscovery(targets)

        assertEquals(listOf("fresh"), targets.map { it.server })
        assertEquals("fresh:9400", sd[0].jsonObject["targets"]!!.jsonArray[0].jsonPrimitive.content)
        assertEquals("fresh", sd[0].jsonObject["labels"]!!.jsonObject["server"]!!.jsonPrimitive.content)
    }

    @Test
    fun `friend and clan rpc calls count as actions`() {
        val simple = SimpleMeterRegistry()
        (SurfMetrics.registry as CompositeMeterRegistry).add(simple)
        RpcMetrics.onServerSuccess = FeatureMetrics::rpcHandled
        try {
            RpcMetrics.record(RpcMetrics.Side.SERVER, "FriendsRpcService", "createFriendRequest", 1, true)
            RpcMetrics.record(RpcMetrics.Side.SERVER, "ClanRpcService", "findClanById", 1, true)

            assertEquals(1.0, simple.find("${SurfMetrics.prefix}.friend.actions").tag("action", "request").counter()?.count())
            assertNull(simple.find("${SurfMetrics.prefix}.clan.actions").counter())
        } finally {
            RpcMetrics.onServerSuccess = null
            (SurfMetrics.registry as CompositeMeterRegistry).remove(simple)
        }
    }
}
