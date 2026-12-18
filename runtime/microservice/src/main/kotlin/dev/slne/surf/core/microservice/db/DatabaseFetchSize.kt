package dev.slne.surf.core.microservice.db

import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcDatabaseConfig

/**
 * Rows PostgreSQL sends per round trip. r2dbc-postgresql buffers 256 messages per query and closes
 * the connection ("Response queue is full") when a large result overruns that buffer, so a batch
 * has to stay well below it.
 */
const val DATABASE_FETCH_SIZE = 128

/** Makes every query without a fetch size of its own read its result in batches. */
fun R2dbcDatabaseConfig.Builder.fetchInBatches() {
    defaultFetchSize = DATABASE_FETCH_SIZE
}
