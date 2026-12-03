package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sound
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.paper.essentials.PaperEssentialsFeature
import dev.slne.surf.core.paper.essentials.service.specialItemService
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.inventory.meta.ItemMeta

object SpecialItemListener : Listener {
    /**
     * Only an item that is really picked up was found: a pickup another plugin cancelled (region
     * protection, event rules) marks and announces nothing. HIGHEST, the last priority that may
     * still change the item.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onPickup(event: EntityPickupItemEvent) {
        val player = event.entity as? Player ?: return
        val itemStack = event.item.itemStack

        if (PaperEssentialsFeature.isSurvivalServer()) {
            return
        }

        if (!specialItemService.isSpecial(itemStack)) {
            return
        }

        if (specialItemService.isAnnounced(itemStack)) {
            return
        }

        specialItemService.markAsAnnounced(itemStack)
        specialItemService.setSpecializedDate(itemStack, System.currentTimeMillis())

        // The lore is stored on the item, so it is written once in the language of the finder.
        val language = player.language()
        val datePattern = SurfTranslations.translator.raw("essentials.listener.special-item-date-pattern", language)
        val foundAt = ZonedDateTime.now().format(DateTimeFormatter.ofPattern(datePattern))

        itemStack.editMeta(ItemMeta::class.java) {
            val lore = it.lore() ?: mutableListOf<Component>()

            lore.addLast(
                loreLine(language, "essentials.listener.special-item-found-by", "player" to player.name.toSmallCaps())
            )
            lore.addLast(loreLine(language, "essentials.listener.special-item-found-at", "date" to foundAt))

            it.lore(lore)
        }

        val item = Component.translatable(itemStack.translationKey())
            .colorIfAbsent(Colors.VARIABLE_VALUE)
            .hoverEvent(itemStack.asHoverEvent())

        forEachPlayer {
            it.sendTranslated("essentials.listener.special-item-announcement", "player" to player.name, "item" to item)

            it.playSound(sound {
                type(Sound.ENTITY_ENDER_DRAGON_GROWL)
            }, net.kyori.adventure.sound.Sound.Emitter.self())
        }
    }

    /** A lore line of [key] in [language]: text without a colour tag is white, never italic. */
    private fun loreLine(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        Component.text()
            .color(Colors.WHITE)
            .decoration(TextDecoration.ITALIC, false)
            .append(SurfTranslations.translate(language, key, *placeholders))
            .build()
}
