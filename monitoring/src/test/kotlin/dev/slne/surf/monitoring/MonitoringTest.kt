package dev.slne.surf.monitoring

import dev.slne.surf.monitoring.error.Capture
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.monitoring.loki.LogErrorInfo
import dev.slne.surf.monitoring.loki.LogLine
import dev.slne.surf.monitoring.loki.LoggerAttribution
import dev.slne.surf.monitoring.loki.LokiPushBody
import dev.slne.surf.monitoring.loki.LokiShipper
import dev.slne.surf.monitoring.metrics.MetricsHttpServer
import dev.slne.surf.monitoring.metrics.RpcMetrics
import dev.slne.surf.monitoring.metrics.SurfMetrics
import io.micrometer.core.instrument.composite.CompositeMeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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

    private fun streams(body: String) = Json.parseToJsonElement(body).jsonObject["streams"]!!.jsonArray

    private fun firstValue(body: String) = streams(body)[0].jsonObject["values"]!!.jsonArray[0].jsonArray

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

    @Test
    fun `the environment reads its variables below the host prefix`() {
        val environment = MonitoringEnvironment.read(
            "SURF_CORE_",
            mapOf(
                "SURF_CORE_LOKI_URL" to "http://loki:3100/",
                "SURF_CORE_METRICS_PORT" to "9400",
                "SURF_CORE_METRICS_TOKEN" to "secret",
                "SURF_CORE_METRICS_BIND" to "10.0.0.5",
            )::get
        )

        assertEquals("http://loki:3100/loki/api/v1/push", environment.lokiPushUrl)
        assertEquals("http://proxy/loki/api/v1/push", MonitoringEnvironment.pushUrl("http://proxy/loki/api/v1/push"))
        assertNull(MonitoringEnvironment.pushUrl("not a url"))
        assertEquals(9400, environment.metricsPort)
        assertEquals("10.0.0.5", environment.metricsBind)
        assertTrue(environment.metricsEndpoint)
        assertEquals("surf", environment.network)
        assertEquals("SURF_CORE_LOKI_URL", environment.nameOf(MonitoringEnvironment.LOKI_URL))
    }

    @Test
    fun `without a token the metrics endpoint stays off`() {
        val environment = MonitoringEnvironment.read("SURF_CORE_", mapOf("SURF_CORE_METRICS_PORT" to "9400")::get)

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

        val body = LokiPushBody.build(identity, lines, { LogErrorInfo("ABCDEF12", "surf-test") })
        val all = streams(body)

        assertEquals(2, all.size)
        val info = all.first { it.jsonObject["stream"]!!.jsonObject.text("level") == "INFO" }.jsonObject
        val stream = info["stream"]!!.jsonObject
        assertEquals("lobby01", stream.text("server"))
        assertEquals("paper", stream.text("platform"))
        val infoValue = info["values"]!!.jsonArray[0].jsonArray
        assertEquals("1000", infoValue[0].jsonPrimitive.content)
        assertEquals("Hello \"world\"\n", infoValue[1].jsonPrimitive.content)
        assertEquals("Server thread", infoValue[2].jsonObject.text("thread"))

        val error = all.first { it.jsonObject["stream"]!!.jsonObject.text("level") == "ERROR" }.jsonObject
        val errorValue = error["values"]!!.jsonArray[0].jsonArray
        assertTrue(errorValue[1].jsonPrimitive.content.startsWith("failed\njava.lang.IllegalStateException: broken"))
        val metadata = errorValue[2].jsonObject
        assertEquals("ABCDEF12", metadata.text("error_code"))
        assertEquals("surf-test", metadata.text("plugin"))
        assertEquals("a-uuid", metadata.text("player"))
    }

    @Test
    fun `the shipped stack trace loses private command arguments and addresses`() {
        val pushed = java.util.concurrent.CopyOnWriteArrayList<String>()
        val shipper = LokiShipper({ identity }, { body ->
            pushed += java.util.zip.GZIPInputStream(body.inputStream()).readBytes().decodeToString()
            204
        })
        val failure = RuntimeException(
            "Unhandled exception executing 'msg Alex my secret' in plugin Msg v1",
            java.net.ConnectException("Connection refused: /203.0.113.7:25565"),
        )
        shipper.start()
        shipper.offer(LogLine(1L, "ERROR", "Minecraft", "Server thread", "Command exception: /msg Alex my secret", thrown = failure))
        shipper.stop()

        val text = streams(pushed.single()).single().jsonObject["values"]!!.jsonArray[0].jsonArray[1].jsonPrimitive.content
        assertTrue(text.startsWith("Command exception: /msg <redacted>\n"), text)
        assertTrue("Unhandled exception executing 'msg <redacted>' in plugin Msg v1" in text, text)
        assertTrue("Connection refused: /<ip>:25565" in text, text)
        assertFalse("secret" in text || "203.0.113.7" in text, text)
    }

    @Test
    fun `every line gets the plugin of its logger and its context as metadata`() {
        val line = LogLine(
            1L, "INFO", "SurfFingerprint", "main", "checked",
            context = mapOf("fingerprint.result" to "success", "plugin" to "spoofed", "1st" to "x", "..." to "dropped"),
        )

        val body = LokiPushBody.build(identity, listOf(line), pluginOf = { if (it == "SurfFingerprint") "surf-fingerprint" else null })
        val metadata = firstValue(body)[2].jsonObject

        assertEquals("surf-fingerprint", metadata.text("plugin"))
        assertEquals("success", metadata.text("fingerprint_result"))
        assertEquals("x", metadata.text("_1st"))
        assertFalse(metadata.containsKey("___"))
    }

    @Test
    fun `logger names resolve to plugins by name or by class`() {
        val attribution = LoggerAttribution(
            pluginNames = { listOf("SurfFingerprint", "LuckPerms") },
            ownerOf = { if (it.startsWith("com.example.fingerprint.")) "SurfFingerprint" else null },
        )

        assertEquals("SurfFingerprint", attribution("surffingerprint"))
        assertEquals("LuckPerms", attribution("[LuckPerms]"))
        assertEquals("SurfFingerprint", attribution("com.example.fingerprint.Checker"))
        assertNull(attribution("Minecraft"))
        assertNull(attribution("com.other.Thing"))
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
        val server = MetricsHttpServer.start(0, "secret", bind = "127.0.0.1") { "surf_core_test 1\n" }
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
    fun `rpc calls are timed by service, method and outcome`() {
        val simple = SimpleMeterRegistry()
        (SurfMetrics.registry as CompositeMeterRegistry).add(simple)
        val handled = mutableListOf<String>()
        RpcMetrics.onServerSuccess = { service, method -> handled += "$service.$method" }
        try {
            val service = RpcMetrics.client(Greeter::class.java, object : Greeter {
                override fun greet(name: String) = "hi $name"
                override fun fail(): String = error("nope")
            })

            assertEquals("hi a", service.greet("a"))
            runCatching { service.fail() }
            RpcMetrics.record(RpcMetrics.Side.SERVER, "Greeter", "greet", 1, true)

            fun count(method: String, outcome: String) = simple.find("${SurfMetrics.prefix}.rpc.client")
                .tags("service", "Greeter", "method", method, "outcome", outcome).timer()?.count() ?: 0
            assertEquals(1, count("greet", "success"))
            assertEquals(1, count("fail", "failure"))
            assertEquals(listOf("Greeter.greet"), handled)
        } finally {
            RpcMetrics.onServerSuccess = null
            (SurfMetrics.registry as CompositeMeterRegistry).remove(simple)
        }
    }

    interface Greeter {
        fun greet(name: String): String
        fun fail(): String
    }
}
