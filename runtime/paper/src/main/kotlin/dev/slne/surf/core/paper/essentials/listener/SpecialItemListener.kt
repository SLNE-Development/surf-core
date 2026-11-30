package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.adventure.sound
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.paper.essentials.PaperEssentialsFeature
import dev.slne.surf.core.paper.essentials.service.specialItemService
import dev.slne.surf.core.paper.essentials.util.util.appendNewLineArrow
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.inventory.meta.ItemMeta

object SpecialItemListener : Listener {
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy 'um' HH:mm")

    @EventHandler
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

        itemStack.editMeta(ItemMeta::class.java) {
            val lore = it.lore() ?: mutableListOf<Component>()

            lore.addLast(buildText {
                appendNewLineArrow()
                text("Gefunden von ".toSmallCaps(), Colors.WHITE)
                variableValue(player.name.toSmallCaps(), TextDecoration.BOLD)
            }.decoration(TextDecoration.ITALIC, false))

            lore.addLast(buildText {
                appendNewLineArrow()
                text("Gefunden am ".toSmallCaps(), Colors.WHITE)
                variableValue(ZonedDateTime.now().format(dateTimeFormatter))
            }.decoration(TextDecoration.ITALIC, false))

            it.lore(lore)
        }

        forEachPlayer {
            it.sendText {
                appendSuccessPrefix()
                variableValue(player.name)
                success(" hat ")

                append {
                    translatable(itemStack.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                    hoverEvent(itemStack.asHoverEvent())
                }
                success(" erhalten!")
            }

            it.playSound(sound {
                type(Sound.ENTITY_ENDER_DRAGON_GROWL)
            }, net.kyori.adventure.sound.Sound.Emitter.self())
        }
    }
}