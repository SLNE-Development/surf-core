package dev.slne.surf.core.paper.vanish.api

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.util.toObjectSet
import dev.slne.surf.core.api.vanish.SurfVanishApi
import dev.slne.surf.core.paper.vanish.service.VanishService
import java.util.*

/** Replaces the read-only `SurfVanishApiClientImpl` of core-client on Paper, where players vanish. */
@AutoService(SurfVanishApi::class)
class SurfVanishApiImpl : SurfVanishApi {
    override fun isVanished(uuid: UUID) = VanishService.isVanished(uuid)
    override fun vanishedPlayers() = VanishService.all()
    override fun onlineVanishedPlayers() =
        VanishService.allOnline().map { it.uniqueId }.toObjectSet()
}
