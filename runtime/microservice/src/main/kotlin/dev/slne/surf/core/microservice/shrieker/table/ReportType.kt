package dev.slne.surf.core.microservice.shrieker.table

import dev.slne.surf.api.core.messages.adventure.buildText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike

/**
 * The category of a report in the legacy shrieker table, which stores it by ordinal: only ever
 * append entries. Shrieker has no API yet (the unused API types `Report` and `ReportType` were
 * removed in 3.1); this enum only describes the existing table.
 */
enum class ReportType(val displayName: String) : ComponentLike {
    CHAT("Chat"),
    TROLLING("Trolling"),
    SKIN("Skin"),
    NAME("Name"),
    BOOSTING("Boosting/IRL-Trading"),
    EXPLOITING("Bugusing"),
    CLAN_NAME("Clan Name"),
    VOICE("Voicechat"),;

    override fun asComponent() = buildText {
        red(displayName)
    }
}