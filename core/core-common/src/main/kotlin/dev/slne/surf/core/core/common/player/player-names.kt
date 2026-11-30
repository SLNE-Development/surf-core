package dev.slne.surf.core.core.common.player

import dev.slne.surf.core.api.player.SurfPlayer

/** The player's current name while online, otherwise their uuid: for messages about online players. */
fun SurfPlayer.nameOrUuid(): String = name ?: uuid.toString()

/** The player's last known name (see [SurfPlayer.lastKnownName]), otherwise their uuid. */
suspend fun SurfPlayer.lastKnownNameOrUuid(): String = lastKnownName() ?: uuid.toString()
