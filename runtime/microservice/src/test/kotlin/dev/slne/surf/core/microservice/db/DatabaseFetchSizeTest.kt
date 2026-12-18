package dev.slne.surf.core.microservice.db

import dev.slne.surf.core.microservice.player.repository.SurfPlayerRepository
import dev.slne.surf.database.libs.io.r2dbc.spi.Connection
import dev.slne.surf.database.libs.io.r2dbc.spi.ConnectionFactory
import dev.slne.surf.database.libs.io.r2dbc.spi.ConnectionFactoryMetadata
import dev.slne.surf.database.libs.io.r2dbc.spi.IsolationLevel
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcDatabaseConfig
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.reactivestreams.Publisher
import org.reactivestreams.Subscription

/**
 * Checks that the fetch size reaches the driver's statement, with a connection that only records
 * it. That PostgreSQL then sends the result in batches is not testable here, there is no
 * PostgreSQL test container in the build.
 */
class DatabaseFetchSizeTest {
    private val fetchSizes = CopyOnWriteArrayList<Int>()

    @Test
    fun `reading all known names asks the driver for batches below its message buffer`() {
        val database = R2dbcDatabase.connect(
            object : ConnectionFactory {
                override fun create(): Publisher<out Connection> = single(proxy(Connection::class.java) as Connection)
                override fun getMetadata() = ConnectionFactoryMetadata { "PostgreSQL" }
            },
            R2dbcDatabaseConfig.Builder().apply {
                explicitDialect = PostgreSQLDialect()
                fetchInBatches()
            }
        )

        runBlocking { suspendTransaction(database) { SurfPlayerRepository.knownNames() } }

        assertEquals(listOf(DATABASE_FETCH_SIZE), fetchSizes)
        assertTrue(DATABASE_FETCH_SIZE < DRIVER_MESSAGE_BUFFER)
    }

    private fun <T> single(value: T?): Publisher<T> = Publisher { subscriber ->
        subscriber.onSubscribe(object : Subscription {
            private var done = false
            override fun request(n: Long) {
                if (done) return
                done = true
                if (value != null) subscriber.onNext(value)
                subscriber.onComplete()
            }

            override fun cancel() = Unit
        })
    }

    /** A do-nothing implementation of [type] that records every `fetchSize(n)` call. */
    private fun proxy(type: Class<*>): Any = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
        if (method.name == "fetchSize") fetchSizes += args[0] as Int
        val result = method.returnType
        when {
            Publisher::class.java.isAssignableFrom(result) -> single<Any>(null)
            result == java.lang.Boolean.TYPE -> false
            result == String::class.java -> "PostgreSQL"
            result == IsolationLevel::class.java -> IsolationLevel.READ_COMMITTED
            result.isInterface -> proxy(result)
            else -> null
        }
    }

    private companion object {
        /** `Queues.SMALL_BUFFER_SIZE`, the size of the driver's queue per query. */
        const val DRIVER_MESSAGE_BUFFER = 256
    }
}
