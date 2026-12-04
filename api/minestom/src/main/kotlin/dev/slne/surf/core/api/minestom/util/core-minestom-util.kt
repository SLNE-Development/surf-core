package dev.slne.surf.core.api.minestom.util

import dev.slne.surf.core.api.command.CommandArgumentLookups
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player

/** This player as a [SurfPlayer]; never fails, the player may not be registered in the network yet. */
public val Player.surfPlayer: SurfPlayer get() = SurfPlayer(uuid)

/** The Minestom player of this [SurfPlayer] if they are online on this server, `null` otherwise. */
public val SurfPlayer.minestomPlayer: Player?
    get() = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(uuid)

public val CommonSurfServer.permission: String get() = CommandArgumentLookups.serverPermission(this)
