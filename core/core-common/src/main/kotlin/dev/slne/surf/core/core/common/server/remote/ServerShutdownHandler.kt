package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.server.CommonSurfServer
import net.kyori.adventure.text.Component

private val listener = requiredService<ServerShutdownHandler>()

interface ServerShutdownHandler {
    /**
     * Shuts this server down when [commonSurfServer] is this server (`null` otherwise). Called on
     * a surf-redis thread: implementations switch to the thread the platform requires.
     */
    suspend fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?): Boolean?

    companion object : ServerShutdownHandler by listener
}