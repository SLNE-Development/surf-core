package dev.slne.surf.core.core.client.permission

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.permission.PermissionRegistrar
import dev.slne.surf.core.core.common.permission.SurfPermissions
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import net.luckperms.api.LuckPerms
import net.luckperms.api.LuckPermsProvider
import net.luckperms.api.query.QueryOptions

/**
 * Makes nodes known to LuckPerms on platforms without a permission registration API (Velocity,
 * Minestom): every node is checked once on the `default` group and the result discarded.
 *
 * Each check passes LuckPerms' permission calculator, which offers the node to its internal
 * registry of known permissions (`PermissionCalculatorMonitored.observePermission` →
 * `PermissionRegistry.offer`, processed asynchronously). That registry feeds the tab completion
 * of `/lpv … permission set` and the node suggestions of the web editor. Only the first check of
 * a node per calculator reaches it, which is all that is needed.
 */
class LuckPermsPermissionRegistrar(private val luckPerms: LuckPerms) : PermissionRegistrar {

    override fun register(nodes: Collection<String>) {
        val group = luckPerms.groupManager.getGroup(DEFAULT_GROUP)
        if (group == null) {
            log.atWarning().log("LuckPerms group '%s' is not loaded; %d permission nodes stay unknown to LuckPerms", DEFAULT_GROUP, nodes.size)
            return
        }

        val permissionData = group.cachedData.getPermissionData(QueryOptions.nonContextual())
        for (node in nodes) {
            permissionData.checkPermission(node)
        }
    }

    companion object {
        private const val DEFAULT_GROUP = "default"
        private val log = logger()

        /**
         * Declares every node of [CorePermissions] and attaches a registrar for the running
         * LuckPerms. Returns `null` (and logs) when LuckPerms is not loaded.
         */
        fun attach(): AutoCloseable? {
            val luckPerms = try {
                LuckPermsProvider.get()
            } catch (e: IllegalStateException) {
                log.atWarning().log("LuckPerms is not loaded; surf-core permission nodes are not registered with it")
                return null
            } catch (e: NoClassDefFoundError) {
                log.atWarning().log("LuckPerms is not installed; surf-core permission nodes are not registered with it")
                return null
            }

            CorePermissions.declareAll()
            val handle = SurfPermissions.attach(LuckPermsPermissionRegistrar(luckPerms))
            log.atInfo().log("Registered %d permission nodes with LuckPerms", SurfPermissions.nodes.size)
            reportKnownNodesLater(luckPerms)
            return handle
        }

        /**
         * LuckPerms processes offered nodes asynchronously; once, a few seconds later, log how many
         * declared nodes it actually knows, so a LuckPerms change that breaks this is noticed.
         */
        private fun reportKnownNodesLater(luckPerms: LuckPerms) {
            CompletableFuture.delayedExecutor(10, TimeUnit.SECONDS).execute {
                runCatching {
                    val known = luckPerms.platform.knownPermissions
                    val declared = SurfPermissions.nodes
                    val missing = declared.filterNot { it in known }
                    if (missing.isEmpty()) {
                        log.atInfo().log("LuckPerms knows all %d surf-core permission nodes", declared.size)
                    } else {
                        log.atWarning().log(
                            "LuckPerms knows %d of %d surf-core permission nodes; missing e.g. %s",
                            declared.size - missing.size, declared.size, missing.take(5)
                        )
                    }
                }.onFailure { log.atWarning().withCause(it).log("Could not read LuckPerms' known permissions") }
            }
        }
    }
}
