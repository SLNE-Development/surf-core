package dev.slne.surf.core.api.player.history.ip

import java.net.InetAddress
import java.time.OffsetDateTime
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

@Serializable
public data class IpAddressHistoryEntry(
    val address: @Contextual InetAddress,
    val lastSeen: @Contextual OffsetDateTime
)
