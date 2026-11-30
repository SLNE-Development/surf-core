package dev.slne.surf.core.core.client.tab.platform

import java.util.*
import net.kyori.adventure.audience.Audience

/**
 * Represents a player who can receive tab list header and footer content.
 */
interface TabViewer {

    /**
     * The unique identifier of this viewer.
     */
    val uuid: UUID

    /**
     * The Adventure [Audience] used to send tab list content to this viewer and resolve
     * audience-specific placeholders.
     */
    val audience: Audience
}
