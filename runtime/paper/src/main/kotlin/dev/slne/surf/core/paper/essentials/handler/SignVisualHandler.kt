package dev.slne.surf.core.paper.essentials.handler

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.paper.packet.lore.SurfPaperPacketLoreHandler
import dev.slne.surf.api.paper.packet.lore.SurfPaperPacketLorePriority
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGN
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_AT
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_BY
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys.SIGNED_TEXT
import io.papermc.paper.persistence.PersistentDataContainerView
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.apache.commons.text.WordUtils
import org.bukkit.inventory.ItemStack

object SignVisualHandler : SurfPaperPacketLoreHandler {

    override val priority = SurfPaperPacketLorePriority.LAST

    /**
     * The lore handler does not know who views the item, so the lore is in the fallback language.
     */
    private const val LANGUAGE = Languages.FALLBACK

    override fun handleLore(
        loreToDisplay: MutableList<Component>,
        pdc: PersistentDataContainerView,
        itemStack: ItemStack
    ) {
        val signerName = SIGN.get(pdc, SIGNED_BY) ?: return
        val signedText = SIGN.get(pdc, SIGNED_TEXT)
        val signedAt = SIGN.get(pdc, SIGNED_AT) ?: return

        val signedAtFormatted = OffsetDateTime.ofInstant(Instant.ofEpochMilli(signedAt), ZoneId.systemDefault())
            .formatDateTime(LANGUAGE)

        loreToDisplay.add(Component.space())

        loreToDisplay.add(loreLine("essentials.sign-lore.signed-by", "signer" to miniMessage.deserialize(signerName)))
        loreToDisplay.add(loreLine("essentials.sign-lore.signed-at", "date" to signedAtFormatted))

        if (signedText != null) {
            loreToDisplay.add(Component.empty())
            loreToDisplay.add(loreLine("essentials.sign-lore.description"))

            signedText
                .split("<br>")
                .flatMap { rawLine ->
                    WordUtils.wrap(rawLine, 50)
                        .split('\n')
                }
                .forEach { line ->
                    if (line.isBlank()) {
                        loreToDisplay.add(Component.empty())
                        return@forEach
                    }

                    loreToDisplay.add(buildText {
                        white(line)
                    }.decoration(TextDecoration.ITALIC, false))
                }

            loreToDisplay.add(Component.empty())
        }
    }

    /** A lore line of [key]: text without a colour tag is white, never italic. */
    private fun loreLine(key: String, vararg placeholders: Pair<String, Any?>): Component =
        Component.text()
            .color(Colors.WHITE)
            .decoration(TextDecoration.ITALIC, false)
            .append(SurfTranslations.translate(LANGUAGE, key, *placeholders))
            .build()
}

/**
 * [SignVisualHandler] for items signed under 3.0.x, which carry only the legacy
 * `surf-core-paper:signed_by` key (see [dev.slne.surf.core.paper.essentials.service.EssentialsKeys]).
 * Items with a current signature are drawn by [SignVisualHandler] alone.
 */
object LegacySignVisualHandler : SurfPaperPacketLoreHandler {
    override val priority = SignVisualHandler.priority

    override fun handleLore(
        loreToDisplay: MutableList<Component>,
        pdc: PersistentDataContainerView,
        itemStack: ItemStack
    ) {
        if (pdc.has(SIGNED_BY.key)) return
        SignVisualHandler.handleLore(loreToDisplay, pdc, itemStack)
    }
}
