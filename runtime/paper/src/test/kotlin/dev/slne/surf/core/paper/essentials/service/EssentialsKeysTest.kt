package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.FLY
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.FLYING
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGN
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_AT
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_BY
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_TEXT
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SPECIAL
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SPECIAL_ANNOUNCED
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SPECIAL_ITEM
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.WORLD
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.WORLD_ACCESS
import java.lang.reflect.Proxy
import org.bukkit.NamespacedKey
import org.bukkit.persistence.PersistentDataContainer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EssentialsKeysTest {

    /** A container backed by [values]: only `has`, `get`, `set` and `remove` are used by the keys. */
    private fun container(values: MutableMap<NamespacedKey, Any> = mutableMapOf()): PersistentDataContainer =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PersistentDataContainer::class.java)) { _, method, args ->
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

    @Test
    fun `keys use the namespace of the former plugin`() {
        assertEquals("surf-essentials", FLYING.key.namespace)
        assertEquals("surf-core-paper", FLYING.legacy.namespace)
        assertEquals("world_access", WORLD_ACCESS.key.key)
        assertEquals(EssentialsKeys.SIGNED_BY.key, SignService.keySignedBy)
    }

    @Test
    fun `data of the old plugin is read without migration`() {
        val pdc = container(mutableMapOf(WORLD_ACCESS.key to true))

        assertEquals(true, WORLD.get(pdc, WORLD_ACCESS))
        assertFalse(WORLD.migrate(pdc))
    }

    @Test
    fun `a legacy lock is read and moved once`() {
        val values = mutableMapOf<NamespacedKey, Any>(WORLD_ACCESS.legacy to true)
        val pdc = container(values)

        assertEquals(true, WORLD.get(pdc, WORLD_ACCESS))
        assertTrue(WORLD.migrate(pdc))
        assertEquals(mapOf(WORLD_ACCESS.key to true), values)
        assertFalse(WORLD.migrate(pdc))
    }

    @Test
    fun `a legacy value of 3_0 wins over the value of the old plugin`() {
        // Locked by the old plugin, unlocked under 3.0.x: the world stays unlocked.
        val values = mutableMapOf<NamespacedKey, Any>(WORLD_ACCESS.key to true, WORLD_ACCESS.legacy to false)
        val pdc = container(values)

        assertEquals(false, WORLD.get(pdc, WORLD_ACCESS))
        WORLD.migrate(pdc)
        assertEquals(mapOf(WORLD_ACCESS.key to false), values)
    }

    @Test
    fun `writing removes the legacy value that would shadow it`() {
        val values = mutableMapOf<NamespacedKey, Any>(FLYING.legacy to true)
        val pdc = container(values)

        FLY.set(pdc, FLYING, false)

        assertEquals(false, FLY.get(pdc, FLYING))
        assertEquals(mapOf(FLYING.key to false), values)
    }

    @Test
    fun `special item keys migrate key by key`() {
        val values = mutableMapOf<NamespacedKey, Any>(SPECIAL.key to true, SPECIAL_ANNOUNCED.legacy to true)
        val pdc = container(values)

        assertTrue(SPECIAL_ITEM.has(pdc, SPECIAL_ANNOUNCED))
        SPECIAL_ITEM.migrate(pdc)
        assertEquals(mapOf(SPECIAL.key to true, SPECIAL_ANNOUNCED.key to true), values)

        SPECIAL_ITEM.remove(pdc, SPECIAL_ANNOUNCED)
        assertFalse(SPECIAL_ITEM.has(pdc, SPECIAL_ANNOUNCED))
    }

    @Test
    fun `a legacy signature is moved as a whole`() {
        val values = mutableMapOf<NamespacedKey, Any>(
            SIGNED_BY.legacy to "Ammo", SIGNED_AT.legacy to 1L, SIGNED_TEXT.legacy to "text",
        )
        val pdc = container(values)

        assertEquals("Ammo", SIGN.get(pdc, SIGNED_BY))
        assertEquals("text", SIGN.get(pdc, SIGNED_TEXT))
        SIGN.migrate(pdc)
        assertEquals(mapOf(SIGNED_BY.key to "Ammo", SIGNED_AT.key to 1L, SIGNED_TEXT.key to "text"), values)
    }

    @Test
    fun `a current signature wins and keeps no legacy text`() {
        // Re-signed without text after the namespace fix: the old text must not reappear.
        val values = mutableMapOf<NamespacedKey, Any>(
            SIGNED_BY.key to "New", SIGNED_AT.key to 2L,
            SIGNED_BY.legacy to "Old", SIGNED_AT.legacy to 1L, SIGNED_TEXT.legacy to "old text",
        )
        val pdc = container(values)

        assertEquals("New", SIGN.get(pdc, SIGNED_BY))
        assertNull(SIGN.get(pdc, SIGNED_TEXT))
        SIGN.migrate(pdc)
        assertEquals(mapOf(SIGNED_BY.key to "New", SIGNED_AT.key to 2L), values)
    }
}
