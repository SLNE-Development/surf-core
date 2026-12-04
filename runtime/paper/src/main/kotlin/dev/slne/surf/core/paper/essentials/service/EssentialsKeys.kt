package dev.slne.surf.core.paper.essentials.service

import io.papermc.paper.persistence.PersistentDataContainerView
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType

/**
 * The persistent data keys of essentials (players, items, worlds).
 *
 * They use the fixed namespace [NAMESPACE] `surf-essentials`, the name of the former standalone
 * plugin, so data written before the merge keeps working and a later plugin rename cannot orphan it
 * again. surf-core 3.0.x wrote some of them with the plugin's own name ([LEGACY_NAMESPACE]
 * `surf-core-paper`); reads fall back to that namespace and [KeyGroup.migrate] moves such values
 * once (worlds when they load, players and their inventories on join, items when essentials edits
 * them). See docs/deployment-checklist.md.
 */
object EssentialsKeys {
    const val NAMESPACE = "surf-essentials"

    /** The namespace surf-core 3.0.x wrote with `NamespacedKey(plugin, …)`. */
    const val LEGACY_NAMESPACE = "surf-core-paper"

    val FLYING = EssentialsKey("flying", PersistentDataType.BOOLEAN)
    val WORLD_ACCESS = EssentialsKey("world_access", PersistentDataType.BOOLEAN)
    val SPECIAL = EssentialsKey("special", PersistentDataType.BOOLEAN)
    val SPECIAL_ANNOUNCED = EssentialsKey("special_announced", PersistentDataType.BOOLEAN)
    val SPECIAL_DATE = EssentialsKey("special_date", PersistentDataType.LONG)
    val SIGNED_BY = EssentialsKey("signed_by", PersistentDataType.STRING)
    val SIGNED_TEXT = EssentialsKey("signed_text", PersistentDataType.STRING)
    val SIGNED_AT = EssentialsKey("signed_at", PersistentDataType.LONG)

    // New in this version (no legacy data exists, the groups only keep the access uniform).
    /**
     * Set when a player switched `/fly` on for themselves: only such a stored `/fly` is bound to
     * the permission. A stored `/fly` without it (given by staff, or written before) is kept.
     */
    val FLYING_SELF_GRANTED = EssentialsKey("flying_self_granted", PersistentDataType.BOOLEAN)

    /**
     * Set when a player made themselves invulnerable with `/god`, which binds it to the permission;
     * the invulnerability itself is stored by Bukkit.
     */
    val GOD = EssentialsKey("god", PersistentDataType.BOOLEAN)

    /** The game mode a player had before `/spectate <target>` switched them to spectator. */
    val SPECTATE_PREVIOUS_GAME_MODE = EssentialsKey("spectate_previous_game_mode", PersistentDataType.STRING)
    val GOD_STATE = KeyGroup(legacyWins = true, GOD)
    val SPECTATE = KeyGroup(legacyWins = true, SPECTATE_PREVIOUS_GAME_MODE)

    // 3.0.x wrote these with the legacy namespace only, so a legacy value is newer than a
    // `surf-essentials` one left by the old plugin.
    val FLY = KeyGroup(legacyWins = true, FLYING, FLYING_SELF_GRANTED)
    val WORLD = KeyGroup(legacyWins = true, WORLD_ACCESS)
    val SPECIAL_ITEM = KeyGroup(legacyWins = true, SPECIAL, SPECIAL_ANNOUNCED, SPECIAL_DATE)

    // /sign wrote `surf-essentials` again from 3.0.x on (commit 687debd8), so a signature in that
    // namespace is the newer one and the three keys belong together.
    val SIGN = KeyGroup(legacyWins = false, SIGNED_BY, SIGNED_TEXT, SIGNED_AT)

    /** The groups found on items. */
    val ITEM_GROUPS = listOf(SPECIAL_ITEM, SIGN)

    /** Migrates the item keys of [item] in place; does nothing (and copies nothing) when none is legacy. */
    fun migrateItem(item: ItemStack?) {
        if (item == null || item.isEmpty) return
        val view = item.persistentDataContainer
        if (ITEM_GROUPS.none { it.needsMigration(view) }) return
        item.editPersistentDataContainer { pdc -> ITEM_GROUPS.forEach { it.migrate(pdc) } }
    }
}

/** A key in [EssentialsKeys.NAMESPACE] with its former [legacy] key. */
class EssentialsKey<P : Any, C : Any>(name: String, val type: PersistentDataType<P, C>) {
    val key = NamespacedKey(EssentialsKeys.NAMESPACE, name)
    val legacy = NamespacedKey(EssentialsKeys.LEGACY_NAMESPACE, name)
}

/**
 * Keys that are read and migrated together. With [legacyWins] a legacy value replaces the current
 * one key by key; without it the current keys win as a whole as soon as one of them is set.
 */
class KeyGroup(val legacyWins: Boolean, vararg keys: EssentialsKey<*, *>) {
    val keys = keys.toList()

    fun needsMigration(pdc: PersistentDataContainerView): Boolean = keys.any { pdc.has(it.legacy) }

    private fun currentWins(pdc: PersistentDataContainerView): Boolean =
        !legacyWins && keys.any { pdc.has(it.key) }

    /** The value of [key], falling back to its legacy key by the rules of this group. */
    fun <P : Any, C : Any> get(pdc: PersistentDataContainerView, key: EssentialsKey<P, C>): C? {
        if (!pdc.has(key.legacy)) return pdc.get(key.key, key.type)
        if (currentWins(pdc)) return pdc.get(key.key, key.type)
        return pdc.get(key.legacy, key.type) ?: pdc.get(key.key, key.type)
    }

    fun has(pdc: PersistentDataContainerView, key: EssentialsKey<*, *>): Boolean = get(pdc, key) != null

    /**
     * Moves every legacy value of this group to the current namespace (by the rules of the group)
     * and removes the legacy keys. Returns whether anything changed.
     */
    fun migrate(pdc: PersistentDataContainer): Boolean {
        if (!needsMigration(pdc)) return false
        val copy = !currentWins(pdc)
        for (key in keys) move(pdc, key, copy)
        return true
    }

    private fun <P : Any, C : Any> move(pdc: PersistentDataContainer, key: EssentialsKey<P, C>, copy: Boolean) {
        if (!pdc.has(key.legacy)) return
        if (copy) {
            pdc.get(key.legacy, key.type)?.let { pdc.set(key.key, key.type, it) }
        }
        pdc.remove(key.legacy)
    }

    /** Writes [value] in the current namespace after migrating, so no legacy value shadows it. */
    fun <P : Any, C : Any> set(pdc: PersistentDataContainer, key: EssentialsKey<P, C>, value: C) {
        migrate(pdc)
        pdc.set(key.key, key.type, value)
    }

    /** Removes [key] in both namespaces. */
    fun remove(pdc: PersistentDataContainer, key: EssentialsKey<*, *>) {
        migrate(pdc)
        pdc.remove(key.key)
    }
}
