@file:Suppress("DEPRECATION")

package dev.slne.surf.core.api.shrieker

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.shrieker.type.ReportType
import kotlinx.serialization.Serializable
import net.kyori.adventure.key.Key

typealias ReportData = Map<Key, String>

/**
 * A player report as stored in the legacy shrieker tables. Shrieker has no RPC services, client
 * side or commands yet, so nothing produces or consumes this type.
 */
@Deprecated("Shrieker has no implementation yet: nothing creates or reads reports. This type will change when it gets one.")
@Serializable
data class Report(
    val reporter: SerializableUUID,
    val reported: SerializableUUID,
    val reportedAt: SerializableOffsetDateTime,

    val type: ReportType,
    val reportData: ReportData,

    val resolved: Boolean,
    val resolvedResult: Boolean?,
    val resolvedBy: SerializableUUID?,
    val resolvedAt: SerializableOffsetDateTime?,

    val internalId: Long,
)