package dev.slne.surf.core.core.client.profile.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.profile.SurfProfileApi
import dev.slne.surf.core.core.client.profile.platform.ProfilePlatform
import java.util.*
import net.kyori.adventure.util.Services

@AutoService(SurfProfileApi::class)
class SurfProfileApiImpl : SurfProfileApi, Services.Fallback {
    override fun openOwnProfileMenu(playerUuid: UUID) {
        ProfilePlatform.openOwnProfileMenu(playerUuid)
    }
}
