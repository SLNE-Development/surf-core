package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SPECIAL
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SPECIAL_ANNOUNCED
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SPECIAL_DATE
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SPECIAL_ITEM
import org.bukkit.inventory.ItemStack

class SpecialItemService {
    fun makeSpecial(item: ItemStack) = item.editPersistentDataContainer {
        SPECIAL_ITEM.set(it, SPECIAL, true)
    }

    fun setSpecializedDate(item: ItemStack, unix: Long) = item.editPersistentDataContainer {
        SPECIAL_ITEM.set(it, SPECIAL_DATE, unix)
    }

    // ItemStack.persistentDataContainer is a read-only view; itemMeta would copy the whole meta.
    fun isSpecial(item: ItemStack): Boolean = SPECIAL_ITEM.get(item.persistentDataContainer, SPECIAL) ?: false

    fun markAsAnnounced(item: ItemStack) = item.editPersistentDataContainer {
        SPECIAL_ITEM.set(it, SPECIAL_ANNOUNCED, true)
    }

    fun unMarkAsAnnounced(item: ItemStack) = item.editPersistentDataContainer {
        SPECIAL_ITEM.remove(it, SPECIAL_ANNOUNCED)
    }

    fun isAnnounced(item: ItemStack) = SPECIAL_ITEM.has(item.persistentDataContainer, SPECIAL_ANNOUNCED)

    companion object {
        val INSTANCE = SpecialItemService()
    }
}

val specialItemService get() = SpecialItemService.INSTANCE
