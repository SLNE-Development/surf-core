package dev.slne.surf.core.paper.core

import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.permission.PermissionRegistrar
import dev.slne.surf.core.core.common.permission.SurfPermissions
import dev.slne.surf.core.paper.plugin
import org.bukkit.Bukkit
import org.bukkit.permissions.Permission

/**
 * Registers every surf-core node as a Bukkit [Permission] (default: op, as surf-api's
 * `PermissionRegistry` does), so LuckPerms and other permission plugins suggest them. Nodes
 * declared off the main thread are registered on it.
 */
object PaperPermissionRegistrar : PermissionRegistrar {
    private var handle: AutoCloseable? = null

    /** Declares every node of [CorePermissions] and registers them; later nodes follow. */
    fun enable() {
        CorePermissions.declareAll()
        handle = SurfPermissions.attach(this)
    }

    fun disable() {
        handle?.close()
        handle = null
    }

    override fun register(nodes: Collection<String>) {
        if (Bukkit.isPrimaryThread()) {
            addPermissions(nodes)
        } else {
            val copy = nodes.toList()
            Bukkit.getGlobalRegionScheduler().execute(plugin) { addPermissions(copy) }
        }
    }

    private fun addPermissions(nodes: Collection<String>) {
        val pluginManager = Bukkit.getPluginManager()
        for (node in nodes) {
            if (pluginManager.getPermission(node) == null) {
                pluginManager.addPermission(Permission(node))
            }
        }
    }
}
