package dev.slne.surf.core.api.player.history.ip

import java.net.InetAddress
import kotlinx.serialization.Serializable

@Serializable
public data class IpAddressHistory(
    val entries: List<IpAddressHistoryEntry>
) {
    public fun getLatestIpAddress(): InetAddress? {
        return entries.maxByOrNull { it.lastSeen }?.address
    }
}
