package dev.slne.surf.monitoring.metrics

import io.micrometer.core.instrument.Tags
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED

/**
 * Latency and failures of RPC calls (`surf_core_rpc_client_seconds` on servers and proxies,
 * `surf_core_rpc_server_seconds` on the microservice), by service, method and outcome.
 *
 * RPC endpoints are suspend functions: a call that suspends finishes when its continuation is
 * resumed, so the continuation is wrapped to stop the clock there.
 */
object RpcMetrics {
    enum class Side(val meter: String) { CLIENT("rpc.client"), SERVER("rpc.server") }

    fun record(side: Side, service: String, method: String, nanos: Long, success: Boolean) {
        SurfMetrics.timer(
            side.meter,
            Tags.of("service", service, "method", method, "outcome", if (success) "success" else "failure"),
        ).record(nanos, java.util.concurrent.TimeUnit.NANOSECONDS)
        if (side == Side.SERVER && success) runCatching { onServerSuccess?.invoke(service, method) }
    }

    /**
     * Called after every successful server-side call (service simple name, method); the host
     * derives its own metrics from it (surf-core: friend and clan actions).
     */
    @Volatile
    var onServerSuccess: ((service: String, method: String) -> Unit)? = null

    /** Wraps the client stub [stub] of [serviceInterface] so every call is timed. */
    fun <Service : Any> client(serviceInterface: Class<Service>, stub: Service): Service =
        wrap(serviceInterface, stub, Side.CLIENT)

    @Suppress("UNCHECKED_CAST")
    fun <Service : Any> wrap(serviceInterface: Class<Service>, target: Service, side: Side): Service {
        if (!serviceInterface.isInterface) return target
        val handler = TimingHandler(serviceInterface.simpleName, target, side)
        return Proxy.newProxyInstance(serviceInterface.classLoader, arrayOf(serviceInterface), handler) as Service
    }

    /**
     * Times a call: [call] receives the arguments (the continuation replaced when the method is a
     * suspend function) and returns the method's result.
     */
    internal fun timed(
        side: Side,
        service: String,
        method: Method,
        args: Array<out Any?>?,
        call: (Array<Any?>) -> Any?,
    ): Any? {
        val start = System.nanoTime()
        val arguments: Array<Any?> = args?.let { arrayOf(*it) } ?: emptyArray()
        val last = arguments.lastOrNull()
        val suspending = last is Continuation<*>
        if (suspending) {
            @Suppress("UNCHECKED_CAST")
            arguments[arguments.lastIndex] = TimingContinuation(last as Continuation<Any?>) { success ->
                record(side, service, method.name, System.nanoTime() - start, success)
            }
        }
        val result = try {
            call(arguments)
        } catch (e: Throwable) {
            record(side, service, method.name, System.nanoTime() - start, false)
            throw e
        }
        // A suspend call that did not suspend returned its value directly (the continuation is
        // not resumed then).
        if (!suspending || result !== COROUTINE_SUSPENDED) {
            record(side, service, method.name, System.nanoTime() - start, true)
        }
        return result
    }

    private class TimingHandler(
        private val service: String,
        private val target: Any,
        private val side: Side,
    ) : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            if (method.declaringClass == Any::class.java) {
                return when (method.name) {
                    "equals" -> proxy === args?.firstOrNull()
                    "hashCode" -> System.identityHashCode(proxy)
                    "toString" -> "Timed($target)"
                    else -> method.invoke(target, *(args ?: emptyArray()))
                }
            }
            return timed(side, service, method, args) { arguments ->
                try {
                    method.invoke(target, *arguments)
                } catch (e: InvocationTargetException) {
                    throw e.targetException
                }
            }
        }
    }

    private class TimingContinuation(
        private val delegate: Continuation<Any?>,
        private val onDone: (Boolean) -> Unit,
    ) : Continuation<Any?> {
        override val context: CoroutineContext get() = delegate.context

        override fun resumeWith(result: Result<Any?>) {
            runCatching { onDone(result.isSuccess) }
            delegate.resumeWith(result)
        }
    }
}

/** This RPC client stub, timed by [RpcMetrics] (`createRpcService<X>().timed()`). */
inline fun <reified Service : Any> Service.timed(): Service = RpcMetrics.client(Service::class.java, this)
