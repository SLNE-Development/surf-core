@file:Suppress("DEPRECATION")

package dev.slne.surf.core.microservice.shrieker.table

import dev.slne.surf.core.api.shrieker.type.ReportType
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.dao.id.LongIdTable

/**
 * Legacy table taken over from surf-shrieker; nothing writes to it yet. [type] is stored by the
 * ordinal of [ReportType].
 */
object ReportsTable : LongIdTable("${CoreSchemas.shrieker}.shrieker_reports") {
    val reporter = nativeUuid("reporter")
    val reported = nativeUuid("reported")
    val reportedAt = offsetDateTime("reported_at")

    val type = enumeration<ReportType>("type")

    val resolved = bool("resolved").default(false)
    val resolvedResult = bool("resolved_result").nullable()
    val resolvedBy = nativeUuid("resolved_by").nullable()
    val resolvedAt = offsetDateTime("resolved_at").nullable()
}