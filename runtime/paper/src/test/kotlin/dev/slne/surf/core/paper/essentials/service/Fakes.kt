package dev.slne.surf.core.paper.essentials.service

import java.lang.reflect.Proxy
import java.util.*
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataContainer

/** A container backed by [values]: only `has`, `get`, `set` and `remove` are used by essentials. */
fun fakeContainer(values: MutableMap<NamespacedKey, Any> = mutableMapOf()): PersistentDataContainer =
    Proxy.newProxyInstance(PersistentDataContainer::class.java.classLoader, arrayOf(PersistentDataContainer::class.java)) { _, method, args ->
        when (method.name) {
            "has" -> values.containsKey(args[0])
            "get" -> values[args[0]]
            "set" -> values.put(args[0] as NamespacedKey, args[2]).let { null }
            "remove" -> values.remove(args[0]).let { null }
            "isEmpty" -> values.isEmpty()
            "getKeys" -> values.keys.toSet()
            else -> throw UnsupportedOperationException(method.name)
        }
    } as PersistentDataContainer

/** The state of a [fakePlayer], readable and writable by the test. */
class FakePlayerState(
    var gameMode: GameMode = GameMode.SURVIVAL,
    var allowFlight: Boolean = false,
    var flying: Boolean = false,
    var invulnerable: Boolean = false,
    val permissions: MutableSet<String> = mutableSetOf(),
    val data: MutableMap<NamespacedKey, Any> = mutableMapOf(),
    val uniqueId: UUID = UUID.randomUUID(),
)

/** A player of [state] that supports the calls of the essentials services. */
fun fakePlayer(state: FakePlayerState): Player {
    val pdc = fakeContainer(state.data)
    return Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { proxy, method, args ->
        when (method.name) {
            "getPersistentDataContainer" -> pdc
            "getUniqueId" -> state.uniqueId
            "getGameMode" -> state.gameMode
            "setGameMode" -> { state.gameMode = args[0] as GameMode; null }
            "getAllowFlight" -> state.allowFlight
            "setAllowFlight" -> { state.allowFlight = args[0] as Boolean; if (!state.allowFlight) state.flying = false; null }
            "isFlying" -> state.flying
            "setFlying" -> { state.flying = args[0] as Boolean; null }
            "isInvulnerable" -> state.invulnerable
            "setInvulnerable" -> { state.invulnerable = args[0] as Boolean; null }
            "hasPermission" -> (args[0] as? String ?: args[0].toString()) in state.permissions
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args[0]
            "toString" -> "FakePlayer"
            else -> throw UnsupportedOperationException(method.name)
        }
    } as Player
}
