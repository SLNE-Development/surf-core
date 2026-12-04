package dev.slne.surf.core.microservice.db

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.currentDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.TransactionManager

/**
 * Serializes the database bootstrap (table creation and schema migrations) between microservice
 * instances that start at the same time.
 *
 * Uses a PostgreSQL **session** advisory lock on the bootstrap transaction's connection. A
 * transaction-level lock would not do: `SchemaUtils.create` commits on its own, which would
 * release it after the first module. Exposed keeps the same connection across those commits
 * until the transaction closes, so the session lock covers the whole bootstrap. A second instance
 * blocks in [withLock] until the first one is done.
 *
 * On failure the lock is released explicitly before the connection goes back to the pool (after a
 * rollback, which only matters if the failure happened before the first commit; later statements
 * autocommit and each schema migration rolls itself back); if the process dies, PostgreSQL
 * releases it with the session.
 */
object BootstrapLock {
    private val log = logger()

    /** Arbitrary constant identifying the surf-core bootstrap among all advisory locks. */
    const val KEY: Long = 0x5355_5246_434F_5245 // "SURFCORE"

    /** Runs [block] while holding the lock. Must be called inside a transaction. */
    suspend fun <T> withLock(block: suspend () -> T): T {
        if (currentDialect !is PostgreSQLDialect) return block()

        val transaction = TransactionManager.current()
        log.atInfo().log("Waiting for the database bootstrap lock")
        transaction.exec("SELECT pg_advisory_lock($KEY)")

        val result = try {
            block()
        } catch (failure: Throwable) {
            runCatching {
                // The failed statement left the transaction aborted; unlocking needs a usable one.
                transaction.rollback()
                transaction.exec("SELECT pg_advisory_unlock($KEY)")
            }.onFailure(failure::addSuppressed)
            throw failure
        }

        transaction.exec("SELECT pg_advisory_unlock($KEY)")
        return result
    }
}
