package dev.slne.surf.core.api.paper.util

import dev.slne.surf.core.api.command.CommandArgumentLookups
import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.LoadingCache
import dev.slne.surf.api.paper.extensions.pluginManager
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerEvent
import org.bukkit.permissions.Permission
import org.bukkit.plugin.PluginManager

/** This player as a [SurfPlayer]. Never fails. */
val Player.surfPlayer: SurfPlayer get() = SurfPlayer(uniqueId)

/** The Bukkit player of this [SurfPlayer], `null` if they are not on this server. */
val SurfPlayer.bukkitPlayer: Player? get() = Bukkit.getPlayer(uuid)

val PlayerEvent.surfPlayer: SurfPlayer get() = this.player.surfPlayer

fun PluginManager.getOrCreatePermission(name: String): Permission {
    return this.getPermission(name) ?: Permission(name).also { this.addPermission(it) }
}

private val permissionCache: LoadingCache<CommonSurfServer, Permission> =
    Caffeine.newBuilder().build { server ->
        pluginManager.getOrCreatePermission(CommandArgumentLookups.serverPermission(server))
    }

val CommonSurfServer.permission: String get() = permissionCache.get(this).name
