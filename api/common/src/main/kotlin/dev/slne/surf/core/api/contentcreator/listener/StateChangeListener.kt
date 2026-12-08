package dev.slne.surf.core.api.contentcreator.listener

import dev.slne.surf.core.api.contentcreator.StreamingPlatform
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import java.util.UUID

/**
 * Told when a content creator goes live or offline on a streaming platform. Register it with
 * `SurfContentCreatorApi.registerStateChangeListener` and unregister it when your plugin is
 * disabled.
 *
 * Called on a background thread (the streaming platform client's event thread or surf-core's
 * state sync), not necessarily the server's main thread; it must not block. An exception is logged and does not stop the other listeners.
 */
public fun interface StateChangeListener {

    /**
     * Called when the state of a [StreamingPlatform] of a content creator has changed.
     *
     * @param playerUuid the minecraft uuid of the affected content creator
     * @param streamingPlatform the streaming platform whose state changed
     * @param newState the new state
     */
    public fun onStateChanged(playerUuid: UUID, streamingPlatform: StreamingPlatform, newState: PlatformState)

}
