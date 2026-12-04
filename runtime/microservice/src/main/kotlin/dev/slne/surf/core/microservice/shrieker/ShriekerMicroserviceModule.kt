package dev.slne.surf.core.microservice.shrieker

import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.shrieker.table.ReportBansTable
import dev.slne.surf.core.microservice.shrieker.table.ReportDataTable
import dev.slne.surf.core.microservice.shrieker.table.ReportsTable

/**
 * Report storage. The microservice only keeps the legacy surf-shrieker tables (so their data
 * survives); there are no RPC services, client side or commands, and `shrieker_bans` has no
 * column for the banned player. Finishing the feature needs a schema migration.
 */
object ShriekerMicroserviceModule : MicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.shrieker, ReportsTable, ReportDataTable, ReportBansTable)
    }
}
