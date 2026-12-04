package dev.slne.surf.monitoring.metrics

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The HTTP endpoint Prometheus scrapes: `GET /metrics` (Prometheus text format) and whatever
 * [route]s a process adds (the microservice's `GET /monitoring/targets`). Every request needs
 * `Authorization: Bearer <token>`.
 *
 * Runs on the JDK's built-in server with two daemon threads, never on a server thread.
 */
class MetricsHttpServer private constructor(
    private val server: HttpServer,
    private val executor: ExecutorService,
    private val token: String,
) {
    /** A response: content type and body. */
    data class Response(val contentType: String, val body: String, val status: Int = 200)

    private val routes = ConcurrentHashMap<String, () -> Response>()

    /** Serves [path] (GET) with [handler]. */
    fun route(path: String, handler: () -> Response) {
        routes[path] = handler
        runCatching { server.removeContext(path) }
        server.createContext(path) { exchange -> handle(exchange, path) }
    }

    val port: Int get() = server.address.port

    private fun handle(exchange: HttpExchange, path: String) {
        exchange.use {
            try {
                if (exchange.requestMethod != "GET") return respond(exchange, Response(TEXT, "Method not allowed\n", 405))
                if (exchange.requestURI.path != path) return respond(exchange, Response(TEXT, "Not found\n", 404))
                if (!authorized(exchange.requestHeaders.getFirst("Authorization"), token)) {
                    exchange.responseHeaders.add("WWW-Authenticate", "Bearer")
                    return respond(exchange, Response(TEXT, "Unauthorized\n", 401))
                }
                val handler = routes[path] ?: return respond(exchange, Response(TEXT, "Not found\n", 404))
                respond(exchange, handler())
            } catch (_: Throwable) {
                runCatching { respond(exchange, Response(TEXT, "Internal error\n", 500)) }
            }
        }
    }

    private fun respond(exchange: HttpExchange, response: Response) {
        val bytes = response.body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", response.contentType)
        exchange.sendResponseHeaders(response.status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
    }

    fun stop() {
        server.stop(0)
        executor.shutdownNow()
    }

    companion object {
        const val TEXT = "text/plain; charset=utf-8"
        const val PROMETHEUS_TEXT = "text/plain; version=0.0.4; charset=utf-8"
        const val JSON = "application/json"

        /**
         * Starts the server on [port] with `GET /metrics`, listening on [bind] (a local host name
         * or IP) or on all interfaces when it is `null`.
         */
        fun start(port: Int, token: String, bind: String? = null, metrics: () -> String): MetricsHttpServer {
            val executor = Executors.newFixedThreadPool(2) { runnable ->
                Thread(runnable, "surf-metrics-http").apply { isDaemon = true }
            }
            val address = if (bind == null) InetSocketAddress(port) else InetSocketAddress(bind, port)
            val http = HttpServer.create(address, 16)
            http.executor = executor
            val server = MetricsHttpServer(http, executor, token)
            server.route("/metrics") { Response(PROMETHEUS_TEXT, metrics()) }
            http.start()
            return server
        }

        /** Whether [header] is `Bearer <token>` (compared in constant time). */
        fun authorized(header: String?, token: String): Boolean {
            if (header == null || !header.startsWith("Bearer ", ignoreCase = true)) return false
            val given = header.substring(7).trim().toByteArray(Charsets.UTF_8)
            return MessageDigest.isEqual(given, token.toByteArray(Charsets.UTF_8))
        }
    }
}
