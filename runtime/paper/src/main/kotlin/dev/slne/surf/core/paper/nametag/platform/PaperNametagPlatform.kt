package dev.slne.surf.core.paper.nametag.platform

import dev.slne.surf.core.paper.coroutine.FeatureLane
import com.google.auto.service.AutoService
import dev.slne.surf.api.paper.inventory.framework.view.util.shift as glyphShift
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.paper.nametag.PaperNametagFeature
import dev.slne.surf.core.paper.plugin
import java.util.*
import kotlinx.coroutines.CoroutineScope
import org.bukkit.Bukkit

@AutoService(NametagPlatform::class)
class PaperNametagPlatform : NametagPlatform {
    override val dataPath get() = PaperNametagFeature.dataPath

    override fun onlinePlayers() = Bukkit.getOnlinePlayers().map { PaperNametagPlayer(it) }

    override fun player(playerUuid: UUID) =
        Bukkit.getPlayer(playerUuid)?.let { PaperNametagPlayer(it) }

    override fun shift(amount: Int) = glyphShift(amount)

    override fun launch(block: suspend CoroutineScope.() -> Unit) = nametagLane.launch(plugin, block)
}

/** Nametag work (platform and listener) runs in order on a lane of its own. */
internal val nametagLane = FeatureLane()
