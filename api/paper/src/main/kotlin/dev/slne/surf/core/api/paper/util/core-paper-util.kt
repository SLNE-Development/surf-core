package dev.slne.surf.core.api.paper.util

import dev.slne.surf.core.api.command.CommandArgumentLookups
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerEvent

/** This player as a [SurfPlayer]. Never fails. */
val Player.surfPlayer: SurfPlayer get() = SurfPlayer(uniqueId)

/** The Bukkit player of this [SurfPlayer], `null` if they are not on this server. */
val SurfPlayer.bukkitPlayer: Player? get() = Bukkit.getPlayer(uuid)

val PlayerEvent.surfPlayer: SurfPlayer get() = this.player.surfPlayer

/**
 * The permission that grants access to this server in the server arguments
 * (`surf.core.server.<name>`), the same string on every platform. Unregistered permissions default
 * to operators in Bukkit, as the registered ones did until 3.0.
 */
val CommonSurfServer.permission: String get() = CommandArgumentLookups.serverPermission(this)
