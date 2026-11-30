package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.paper.essentials.util.util.translatable
import io.papermc.paper.advancement.AdvancementDisplay
import org.bukkit.GameRules
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerAdvancementDoneEvent

object AdvancementListener : Listener {
    @EventHandler
    fun onAdvancementDone(event: PlayerAdvancementDoneEvent) {
        val display = event.advancement.display ?: return
        val player = event.player

        if (event.message() == null) {
            return
        }

        if (player.world.getGameRuleValue(GameRules.SHOW_ADVANCEMENT_MESSAGES) == false) {
            return
        }

        val translationKey = when (display.frame()) {
            AdvancementDisplay.Frame.TASK -> "chat.type.advancement.task"
            AdvancementDisplay.Frame.CHALLENGE -> "chat.type.advancement.challenge"
            else -> "chat.type.advancement.goal"
        }

        event.message(buildText {
            appendInfoPrefix()
            translatable(
                translationKey,
                player.displayName().colorIfAbsent(Colors.VARIABLE_VALUE),
                event.advancement.displayName().colorIfAbsent(Colors.YELLOW)
            ).colorIfAbsent(Colors.SPACER)
        })
    }
}