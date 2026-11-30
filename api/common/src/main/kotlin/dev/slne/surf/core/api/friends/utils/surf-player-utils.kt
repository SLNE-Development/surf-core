package dev.slne.surf.core.api.friends.utils

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer
import java.util.*

suspend fun UUID.toSurfPlayer() = SurfCoreApi.getPlayer(this)
    ?: SurfCoreApi.getOfflinePlayer(this)

fun SurfPlayer?.displayName() = buildText {
    variableValue(this@displayName?.username ?: "unknown")
}
