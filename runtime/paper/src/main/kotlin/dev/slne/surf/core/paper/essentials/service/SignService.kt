package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.paper.plugin
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

object SignService {
    val keySignedBy = NamespacedKey("surf-essentials", "signed_by")
    val keySignedText = NamespacedKey("surf-essentials", "signed_text")
    val keySignedAt = NamespacedKey("surf-essentials", "signed_at")

    fun sign(item: ItemStack, signerName: String, text: String?) {
        item.editPersistentDataContainer {
            it.set(keySignedBy, PersistentDataType.STRING, signerName)
            it.set(keySignedAt, PersistentDataType.LONG, System.currentTimeMillis())
            if (text != null) {
                it.set(keySignedText, PersistentDataType.STRING, text)
            } else {
                it.remove(keySignedText)
            }
        }
    }
}

