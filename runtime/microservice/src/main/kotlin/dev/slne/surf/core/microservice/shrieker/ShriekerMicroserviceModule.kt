package dev.slne.surf.core.microservice.shrieker

import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.shrieker.table.ReportBansTable
import dev.slne.surf.core.microservice.shrieker.table.ReportDataTable
import dev.slne.surf.core.microservice.shrieker.table.ReportsTable

/** Report storage. The microservice keeps the tables; it has no RPC services yet. */
object ShriekerMicroserviceModule : MicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.shrieker, ReportsTable, ReportDataTable, ReportBansTable)
    }
}
