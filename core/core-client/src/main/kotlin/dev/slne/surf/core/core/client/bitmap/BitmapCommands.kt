package dev.slne.surf.core.core.client.bitmap

import dev.slne.surf.api.core.service.PlayerLookupService
import dev.slne.surf.core.api.bitmap.head.composeHead
import dev.slne.surf.core.api.bitmap.head.getHeadRowsByUuid
import dev.slne.surf.core.api.bitmap.provider.BitmapProvider
import dev.slne.surf.core.api.bitmap.provider.parseBackgroundColor
import dev.slne.surf.core.api.bitmap.provider.parseForegroundColor
import dev.slne.surf.core.api.bitmap.provider.parseShadowColor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.api.core.util.logger
import kotlinx.coroutines.CancellationException
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.minimessage.MiniMessage

/**
 * The admin actions of `/surfcore bitmap` (the former `/lettergen`) every platform runs. Every
 * answer is rendered in the language of the receiving audience.
 */
object BitmapCommands {
    private val log = logger()

    const val TRANSLATE_DESCRIPTION = "bitmap.admin.help.translate"
    const val TRANSLATE_ARGUMENTS = "<foreground> <shadow> <background> <affix> <text>"
    const val HEAD_DESCRIPTION = "bitmap.admin.help.head"
    const val HEAD_ARGUMENTS = "<player> [scale]"

    /**
     * Translates [text] into its bitmap representation and sends it to [audience], with a hover
     * and click that copy the serialized component to the clipboard.
     *
     * The colour inputs are parsed as hex colours and fall back to their defaults when invalid.
     */
    fun translate(
        audience: Audience,
        foregroundInput: String,
        shadowInput: String,
        backgroundInput: String,
        affixAmount: Int,
        text: String,
    ) {
        val component = BitmapProvider.translateToComponent(
            text,
            parseForegroundColor(foregroundInput),
            parseBackgroundColor(backgroundInput),
            parseShadowColor(shadowInput),
            affixAmount
        )

        val result = component
            .hoverEvent(audience.translate("bitmap.translate.copy-hover"))
            .clickEvent(ClickEvent.copyToClipboard(MiniMessage.miniMessage().serialize(component)))

        audience.sendTranslated("bitmap.translate.result", "text" to text, "result" to result)
    }

    /**
     * Looks up the player named [playerName], renders their head at [scale] (original size when
     * `null`) and sends it to [audience]; sends an error when no such player exists or their skin
     * cannot be loaded from Mojang (logged).
     */
    suspend fun head(audience: Audience, playerName: String, scale: Int?) {
        val playerUuid = PlayerLookupService.getUuid(playerName) ?: run {
            audience.sendTranslated("bitmap.head.player-not-found", "player" to playerName)
            return
        }

        val rows = try {
            getHeadRowsByUuid(playerUuid, scale ?: 1)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            log.atWarning().withCause(exception).log("Failed to load the head of %s (%s)", playerName, playerUuid)
            audience.sendTranslated("bitmap.head.failed", "player" to playerName)
            return
        }

        audience.sendMessage(composeHead(rows))
    }
}
