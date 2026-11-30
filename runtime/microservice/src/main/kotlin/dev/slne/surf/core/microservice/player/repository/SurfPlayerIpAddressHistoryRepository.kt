package dev.slne.surf.core.microservice.player.repository

import dev.slne.surf.core.api.player.history.ip.IpAddressHistory
import dev.slne.surf.core.api.player.history.ip.IpAddressHistoryEntry
import dev.slne.surf.core.microservice.player.table.SurfPlayerIpAddressHistoriesTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import java.net.InetAddress
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

/** IP addresses players joined from. Every function must be called inside a transaction. */
object SurfPlayerIpAddressHistoryRepository {
    /** Adds [address] unless it is already the latest entry of the player. */
    suspend fun addIfChanged(uuid: UUID, address: InetAddress, now: OffsetDateTime) {
        if (getIpAddressHistory(uuid).getLatestIpAddress() == address) return

        SurfPlayerIpAddressHistoriesTable.insert {
            it[playerUuid] = uuid
            it[ipAddress] = address
            it[lastSeen] = now
        }
    }

    suspend fun getIpAddressHistory(uuid: UUID): IpAddressHistory {
        val entries = SurfPlayerIpAddressHistoriesTable.selectAll()
            .where(SurfPlayerIpAddressHistoriesTable.playerUuid eq uuid).map {
                IpAddressHistoryEntry(
                    address = it[SurfPlayerIpAddressHistoriesTable.ipAddress],
                    lastSeen = it[SurfPlayerIpAddressHistoriesTable.lastSeen]
                )
            }.toList()

        return IpAddressHistory(entries)
    }
}
