package dev.slne.surf.core.minestom.nametag.platform

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.minestomScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.api.minestom.inventory.framework.view.util.shift as glyphShift
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.minestom.nametag.NametagMinestomFeature
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@AutoService(NametagPlatform::class)
class MinestomNametagPlatform : NametagPlatform {
    override val dataPath get() = NametagMinestomFeature.dataDirectory

    override fun onlinePlayers() =
        ConnectionManager.onlinePlayers.map { MinestomNametagPlayer(it) }

    override fun player(playerUuid: UUID) =
        ConnectionManager.getOnlinePlayerByUuid(playerUuid)?.let { MinestomNametagPlayer(it) }

    override fun shift(amount: Int) = glyphShift(amount)

    override fun launch(block: suspend CoroutineScope.() -> Unit) =
        minestomScope.launch(block = block)
}
