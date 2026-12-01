package dev.slne.surf.core.core.common.error

import dev.slne.surf.core.core.common.monitoring.RpcMetrics
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException

/**
 * Wraps an RPC service implementation so every failure of one of its endpoints is reported with
 * the service and method as tags (`rpc.service`, `rpc.method`) and the [feature], then rethrown
 * unchanged: surf-rabbitmq still answers the caller with the error and logs it (that log line is
 * recognised as already reported).
 *
 * RPC endpoints are suspend functions. A failure after a suspension does not leave the call as an
 * exception but resumes the caller's continuation with it, so the continuation passed in is
 * wrapped as well.
 */
object ReportingRpcService {
    inline fun <reified Service : Any> wrap(implementation: Service, feature: String? = null): Service =
        wrap(Service::class.java, implementation, feature)

    @Suppress("UNCHECKED_CAST")
    fun <Service : Any> wrap(serviceInterface: Class<Service>, implementation: Service, feature: String? = null): Service {
        require(serviceInterface.isInterface) { "${serviceInterface.name} is not an interface" }
        val handler = Handler(serviceInterface.name, implementation, feature)
        return Proxy.newProxyInstance(serviceInterface.classLoader, arrayOf(serviceInterface), handler) as Service
    }

    private class Handler(
        private val serviceName: String,
        private val implementation: Any,
        private val feature: String?,
    ) : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            if (method.declaringClass == Any::class.java) {
                return when (method.name) {
                    "equals" -> proxy === args?.firstOrNull()
                    "hashCode" -> System.identityHashCode(proxy)
                    "toString" -> "Reporting($implementation)"
                    else -> method.invoke(implementation, *(args ?: emptyArray()))
                }
            }

            val arguments: Array<Any?> = args?.let { arrayOf(*it) } ?: emptyArray()
            val last = arguments.lastOrNull()
            if (last is Continuation<*>) {
                @Suppress("UNCHECKED_CAST")
                arguments[arguments.lastIndex] = ReportingContinuation(last as Continuation<Any?>) { report(method, it) }
            }

            return try {
                // Also the handler latency of the microservice (surf_core_rpc_server_seconds).
                RpcMetrics.timed(RpcMetrics.Side.SERVER, serviceName.substringAfterLast('.'), method, arguments) {
                    method.invoke(implementation, *it)
                }
            } catch (e: InvocationTargetException) {
                val cause = e.targetException
                report(method, cause)
                throw cause
            }
        }

        private fun report(method: Method, failure: Throwable) {
            if (failure is CancellationException) return
            SurfErrorReporter.report(
                failure,
                Capture.RPC,
                ErrorDetails(
                    feature = feature,
                    tags = mapOf("rpc.service" to serviceName, "rpc.method" to method.name),
                ),
            )
        }
    }

    private class ReportingContinuation(
        private val delegate: Continuation<Any?>,
        private val onFailure: (Throwable) -> Unit,
    ) : Continuation<Any?> {
        override val context: CoroutineContext get() = delegate.context

        override fun resumeWith(result: Result<Any?>) {
            result.exceptionOrNull()?.let { runCatching { onFailure(it) } }
            delegate.resumeWith(result)
        }
    }
}
