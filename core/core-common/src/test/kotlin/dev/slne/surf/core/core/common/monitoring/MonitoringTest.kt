package dev.slne.surf.core.core.common.monitoring

import dev.slne.surf.core.core.common.error.Capture
import dev.slne.surf.core.core.common.error.SurfErrorReporter
import dev.slne.surf.core.core.common.monitoring.loki.LogErrorInfo
import dev.slne.surf.core.core.common.monitoring.loki.LogLine
import dev.slne.surf.core.core.common.monitoring.loki.LokiPushBody
import io.micrometer.core.instrument.composite.CompositeMeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MonitoringTest {
    private val identity = MonitoringIdentity("surf", "paper", "lobby01", "lobby")

    @Test
    fun `the environment turns a Loki base url into the push endpoint`() {
        val environment = MonitoringEnvironment.read(
            mapOf(
                "SURF_CORE_LOKI_URL" to "http://loki:3100/",
                "SURF_CORE_METRICS_PORT" to "9400",
                "SURF_CORE_METRICS_TOKEN" to "secret",
            )::get
        )

        assertEquals("http://loki:3100/loki/api/v1/push", environment.lokiPushUrl)
        assertEquals("http://proxy/loki/api/v1/push", MonitoringEnvironment.pushUrl("http://proxy/loki/api/v1/push"))
        assertNull(MonitoringEnvironment.pushUrl("not a url"))
        assertEquals(9400, environment.metricsPort)
        assertTrue(environment.metricsEndpoint)
        assertEquals("surf", environment.network)
    }

    @Test
    fun `without a token the metrics endpoint stays off`() {
        val environment = MonitoringEnvironment.read(mapOf("SURF_CORE_METRICS_PORT" to "9400")::get)

        assertFalse(environment.metricsEndpoint)
        assertFalse(environment.logShipping)
    }

    @Test
    fun `the push body has the stream labels and the structured metadata`() {
        val failure = IllegalStateException("broken")
        val lines = listOf(
            LogLine(1_000L, "INFO", "Minecraft", "Server thread", "§aHello \"world\"\n\u001B[0m"),
            LogLine(2_000L, "ERROR", "plugin", "worker", "failed", thrown = failure, player = "a-uuid"),
        )

        val body = LokiPushBody.build(identity, lines) { LogErrorInfo("ABCDEF12", "surf-test") }
        val streams = Json.parseToJsonElement(body).jsonObject["streams"]!!.jsonArray

        assertEquals(2, streams.size)
        val info = streams.first { it.jsonObject["stream"]!!.jsonObject["level"]!!.jsonPrimitive.content == "INFO" }.jsonObject
        val stream = info["stream"]!!.jsonObject
        assertEquals("lobby01", stream["server"]!!.jsonPrimitive.content)
        assertEquals("paper", stream["platform"]!!.jsonPrimitive.content)
        val infoValue = info["values"]!!.jsonArray[0].jsonArray
        assertEquals("1000", infoValue[0].jsonPrimitive.content)
        assertEquals("Hello \"world\"\n", infoValue[1].jsonPrimitive.content)
        assertEquals("Server thread", infoValue[2].jsonObject["thread"]!!.jsonPrimitive.content)

        val error = streams.first { it.jsonObject["stream"]!!.jsonObject["level"]!!.jsonPrimitive.content == "ERROR" }.jsonObject
        val errorValue = error["values"]!!.jsonArray[0].jsonArray
        assertTrue(errorValue[1].jsonPrimitive.content.startsWith("failed\njava.lang.IllegalStateException: broken"))
        val metadata = errorValue[2].jsonObject
        assertEquals("ABCDEF12", metadata["error_code"]!!.jsonPrimitive.content)
        assertEquals("surf-test", metadata["plugin"]!!.jsonPrimitive.content)
        assertEquals("a-uuid", metadata["player"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a reported throwable carries its code into the log line`() {
        val failure = RuntimeException("x")
        val code = SurfErrorReporter.report(failure, Capture.LOG)

        assertEquals(code, SurfErrorReporter.logInfoOf(failure)?.code)
        assertEquals(code, SurfErrorReporter.logInfoOf(RuntimeException("wrapped", failure))?.code)
        assertNull(SurfErrorReporter.logInfoOf(RuntimeException("never reported"))?.code)
    }

    @Test
    fun `only the right bearer token is accepted`() {
        assertTrue(MetricsHttpServer.authorized("Bearer secret", "secret"))
        assertTrue(MetricsHttpServer.authorized("bearer secret", "secret"))
        assertFalse(MetricsHttpServer.authorized("Bearer wrong", "secret"))
        assertFalse(MetricsHttpServer.authorized("Basic secret", "secret"))
        assertFalse(MetricsHttpServer.authorized(null, "secret"))
    }

    @Test
    fun `the metrics endpoint serves the registry and refuses requests without the token`() {
        val server = MetricsHttpServer.start(0, "secret") { "surf_core_test 1\n" }
        try {
            val client = HttpClient.newHttpClient()
            fun get(token: String?): HttpResponse<String> {
                val request = HttpRequest.newBuilder(URI("http://127.0.0.1:${server.port}/metrics"))
                    .apply { token?.let { header("Authorization", "Bearer $it") } }
                    .build()
                return client.send(request, HttpResponse.BodyHandlers.ofString())
            }

            assertEquals(401, get(null).statusCode())
            assertEquals(401, get("wrong").statusCode())
            val ok = get("secret")
            assertEquals(200, ok.statusCode())
            assertEquals("surf_core_test 1\n", ok.body())
        } finally {
            server.stop()
        }
    }

    @Test
    fun `stale targets are left out of the service discovery`() {
        val now = 100_000_000L
        val json = Json
        fun entry(server: String, lastSeen: Long) = server to json.encodeToString(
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
    fun `rpc calls are timed by service, method and outcome`() {
        val simple = SimpleMeterRegistry()
        (SurfMetrics.registry as CompositeMeterRegistry).add(simple)
        try {
            val service = RpcMetrics.client(Greeter::class.java, object : Greeter {
                override fun greet(name: String) = "hi $name"
                override fun fail(): String = error("nope")
            })

            assertEquals("hi a", service.greet("a"))
            runCatching { service.fail() }

            fun count(method: String, outcome: String) = simple.find("surf.core.rpc.client")
                .tags("service", "Greeter", "method", method, "outcome", outcome).timer()?.count() ?: 0
            assertEquals(1, count("greet", "success"))
            assertEquals(1, count("fail", "failure"))
        } finally {
            (SurfMetrics.registry as CompositeMeterRegistry).remove(simple)
        }
    }

    @Test
    fun `friend and clan rpc calls count as actions`() {
        val simple = SimpleMeterRegistry()
        (SurfMetrics.registry as CompositeMeterRegistry).add(simple)
        try {
            RpcMetrics.record(RpcMetrics.Side.SERVER, "FriendsRpcService", "createFriendRequest", 1, true)
            RpcMetrics.record(RpcMetrics.Side.SERVER, "ClanRpcService", "findClanById", 1, true)

            assertEquals(1.0, simple.find("surf.core.friend.actions").tag("action", "request").counter()?.count())
            assertNull(simple.find("surf.core.clan.actions").counter())
        } finally {
            (SurfMetrics.registry as CompositeMeterRegistry).remove(simple)
        }
    }

    interface Greeter {
        fun greet(name: String): String
        fun fail(): String
    }
}
