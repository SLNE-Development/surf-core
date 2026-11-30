package dev.slne.surf.core.core.client.contentcreator

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import dev.slne.surf.core.core.client.contentcreator.config.config
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import java.util.*
import net.kyori.adventure.text.Component

/**
 * Renders the tag that marks a content creator as currently streaming.
 */
object LiveTagRenderer {

    /**
     * Renders the live tag for the content creator behind [playerUuid], or an empty component if
     * that player is no known content creator.
     *
     * @param space whether the tag is prefixed with a space
     */
    fun render(playerUuid: UUID, space: Boolean): Component {
        if (!isLive(playerUuid)) {
            return Component.empty()
        }

        return renderTag(true, space, miniMessage.deserialize(config.liveTag))
    }

    /**
     * Whether the content creator behind [playerUuid] is live on any platform.
     */
    fun isLive(playerUuid: UUID): Boolean {
        val creator = ContentCreatorService.getContentCreator(playerUuid) ?: return false

        return PlatformType.entries
            .any { creator.getStreamingPlatform(it)?.state == PlatformState.ONLINE }
    }

    internal fun renderTag(live: Boolean, space: Boolean, liveTag: Component): Component {
        if (!live) {
            return Component.empty()
        }

        return buildText {
            if (space) {
                appendSpace()
            }
            append(liveTag)
        }
    }
}
