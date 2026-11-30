package dev.slne.surf.core.core.common.permission

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Declares permission nodes. Every node surf-core checks is created through one registry
 * ([permissionRegistry]), on every platform, so each platform can make all of them known to its
 * permission plugin (see [PermissionRegistrar]).
 */
interface SurfPermissionRegistry {
    /** Declares [node] and returns it, like surf-api's `PermissionRegistry.create`. Idempotent. */
    fun create(node: String): String

    /** Every node declared so far, in declaration order. */
    val nodes: Set<String>
}

/**
 * Makes declared nodes known to the permission system of one platform (Bukkit permissions on Paper,
 * LuckPerms' known-permission registry on Velocity and Minestom). Attached with
 * [SurfPermissions.attach]; it first receives every node declared so far, then each node declared
 * later, once.
 *
 * [register] may be called from any thread and must not block for long.
 */
fun interface PermissionRegistrar {
    fun register(nodes: Collection<String>)
}

/** The one registry of surf-core. Feature permission groups delegate to it. */
fun permissionRegistry(): SurfPermissionRegistry = SurfPermissions

/**
 * The one [SurfPermissionRegistry] instance. Nodes declared at runtime (e.g. commandcontrol's
 * config-defined group permissions) go through [create] like the static ones and reach every
 * attached [PermissionRegistrar].
 */
object SurfPermissions : SurfPermissionRegistry {
    private val lock = Any()
    private val declared = LinkedHashSet<String>()
    private val registrars = CopyOnWriteArrayList<PermissionRegistrar>()

    override fun create(node: String): String {
        require(node.isNotBlank() && node.none { it.isWhitespace() }) {
            "Invalid permission node '$node': must be non-blank without whitespace"
        }

        synchronized(lock) {
            if (declared.add(node)) {
                registrars.forEach { it.register(listOf(node)) }
            }
        }
        return node
    }

    override val nodes: Set<String>
        get() = synchronized(lock) { declared.toSet() }

    /**
     * Attaches [registrar]: it receives every node declared so far at once and every later node as
     * it is declared. Returns a handle that detaches it again.
     */
    fun attach(registrar: PermissionRegistrar): AutoCloseable {
        synchronized(lock) {
            registrars += registrar
            if (declared.isNotEmpty()) registrar.register(declared.toList())
        }
        return AutoCloseable { registrars -= registrar }
    }
}
