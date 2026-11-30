package dev.slne.surf.core.microservice.shrieker

import dev.slne.surf.core.microservice.PlayerMicroserviceModule
import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.shrieker.table.ReportBansTable
import dev.slne.surf.core.microservice.shrieker.table.ReportDataTable
import dev.slne.surf.core.microservice.shrieker.table.ReportsTable

/** Report storage. The microservice keeps the tables; it has no RPC services yet. */
object ShriekerMicroserviceModule : PlayerMicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(PlayerSchemas.shrieker, ReportsTable, ReportDataTable, ReportBansTable)
    }
}
