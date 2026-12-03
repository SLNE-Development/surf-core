package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGN
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_AT
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_BY
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_TEXT
import org.bukkit.inventory.ItemStack

object SignService {
    val keySignedBy = SIGNED_BY.key

    fun sign(item: ItemStack, signerName: String, text: String?) {
        item.editPersistentDataContainer {
            SIGN.set(it, SIGNED_BY, signerName)
            SIGN.set(it, SIGNED_AT, System.currentTimeMillis())
            if (text != null) {
                SIGN.set(it, SIGNED_TEXT, text)
            } else {
                SIGN.remove(it, SIGNED_TEXT)
            }
        }
    }
}
