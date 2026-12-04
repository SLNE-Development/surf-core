package dev.slne.surf.core.microservice.transaction.db.transaction

import dev.slne.surf.core.microservice.transaction.db.transaction.access.TransactionWriter
import dev.slne.surf.core.microservice.transaction.db.transaction.support.TransactionRules
import dev.slne.surf.database.libs.io.r2dbc.spi.Connection
import dev.slne.surf.database.libs.io.r2dbc.spi.ConnectionFactory
import dev.slne.surf.database.libs.io.r2dbc.spi.ConnectionFactoryMetadata
import dev.slne.surf.database.libs.io.r2dbc.spi.IsolationLevel
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcDatabaseConfig
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.lang.reflect.Proxy
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.reactivestreams.Publisher
import org.reactivestreams.Subscription

/**
 * Pins the SQL of the ledger's balance rule and row locks, rendered for PostgreSQL without a
 * database (a connection that does nothing). The reference form of the rule is tested in
 * [TransactionRulesTest]; that the database then serializes concurrent writers is not testable
 * here, there is no PostgreSQL test container in the build.
 */
class TransactionSqlTest {
    private val transactions = "\"surf-transaction\".transactions"

    @Test
    fun `the balance predicate counts committed rows and unexpired pending debits`() {
        val sql = render { TransactionRules.availableBalancePredicate(CurrentTimestamp).toString() }

        assertEquals(
            "($transactions.\"state\" = 'COMMITTED') OR (" +
                    "($transactions.\"state\" = 'PENDING') AND ($transactions.amount < 0) AND " +
                    "($transactions.expires_at IS NOT NULL) AND ($transactions.expires_at > CURRENT_TIMESTAMP))",
            sql
        )
    }

    @Test
    fun `accounts are locked for update in id order`() {
        val sql = render { TransactionWriter.lockAccountsQuery(setOf(UUID.randomUUID())).prepareSQL(this, prepared = true) }

        assertTrue(sql.endsWith(" FOR UPDATE"), sql)
        assertTrue("ORDER BY \"surf-transaction\".accounts.id ASC" in sql, sql)
    }

    private fun render(block: suspend dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcTransaction.() -> String) =
        runBlocking { suspendTransaction(database, statement = block) }

    private companion object {
        private val database = R2dbcDatabase.connect(
            object : ConnectionFactory {
                override fun create(): Publisher<out Connection> = single(proxy(Connection::class.java) as Connection)
                override fun getMetadata() = ConnectionFactoryMetadata { "PostgreSQL" }
            },
            R2dbcDatabaseConfig.Builder().apply { explicitDialect = PostgreSQLDialect() }
        )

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

        /** A do-nothing implementation of [type]: empty publishers, false, nested do-nothings. */
        private fun proxy(type: Class<*>): Any = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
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
    }
}
